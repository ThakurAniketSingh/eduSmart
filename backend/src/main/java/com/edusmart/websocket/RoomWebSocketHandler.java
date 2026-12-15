package com.edusmart.websocket;

import com.edusmart.dto.ParticipantResponse;
import com.edusmart.model.ChatMessage;
import com.edusmart.model.Room;
import com.edusmart.service.ChatService;
import com.edusmart.service.CodeExecutionService;
import com.edusmart.service.PresenceService;
import com.edusmart.service.RoomService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Handles the /ws/room/{roomCode} WebSocket endpoint for presence, chat,
 * collaborative code updates, whiteboard sync, and interactive code execution.
 */
@Component
public class RoomWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(RoomWebSocketHandler.class);

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, Set<WebSocketSession>> roomSessions = new ConcurrentHashMap<>();
    private final Map<String, List<Map<String, Object>>> roomWhiteboardHistory = new ConcurrentHashMap<>();

    private final PresenceService presenceService;
    private final ChatService chatService;
    private final RoomService roomService;
    private final CodeExecutionService codeExecutionService;

    public RoomWebSocketHandler(PresenceService presenceService,
                                ChatService chatService,
                                RoomService roomService,
                                CodeExecutionService codeExecutionService) {
        this.presenceService = presenceService;
        this.chatService = chatService;
        this.roomService = roomService;
        this.codeExecutionService = codeExecutionService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession rawSession) {
        WebSocketSession session = new ConcurrentWebSocketSessionDecorator(rawSession, 5000, 1024 * 1024 * 10);

        String roomCode = extractRoomCode(session);
        String displayName = extractQueryParam(session, "displayName", "Guest");
        String role = extractQueryParam(session, "role", "USER");

        session.getAttributes().put("roomCode", roomCode);
        session.getAttributes().put("displayName", displayName);
        session.getAttributes().put("role", role);

        roomSessions.computeIfAbsent(roomCode, code -> new CopyOnWriteArraySet<>()).add(session);
        presenceService.addParticipant(roomCode, session, displayName, role);
        roomService.markRoomAsActive(roomCode);

        log.info("WebSocket connected: room={} user={} role={}", roomCode, displayName, role);

        broadcastPresence(roomCode, "JOIN", displayName);

        List<Map<String, Object>> wbHistory = roomWhiteboardHistory.get(roomCode);
        if (wbHistory != null && !wbHistory.isEmpty()) {
            sendSafely(session, writeJson(WsMessage.builder()
                    .type("WHITEBOARD_SNAPSHOT")
                    .payload(Map.of("events", wbHistory))
                    .build()));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String roomCode = (String) session.getAttributes().get("roomCode");
        String displayName = (String) session.getAttributes().get("displayName");
        if (roomCode == null) {
            return;
        }

        Set<WebSocketSession> sessions = roomSessions.get(roomCode);
        if (sessions != null) {
            sessions.removeIf(s -> s.getId().equals(session.getId()));
            if (sessions.isEmpty()) {
                roomSessions.remove(roomCode);
            }
        }
        presenceService.removeParticipant(roomCode, session);
        codeExecutionService.stopRun(session.getId());

        log.info("WebSocket disconnected: room={} user={}", roomCode, displayName);

        if (Boolean.TRUE.equals(session.getAttributes().get("kicked"))) {
            return;
        }

        if (presenceService.getParticipants(roomCode).isEmpty()) {
            roomService.markRoomAsEmpty(roomCode);
        } else {
            broadcastPresence(roomCode, "LEAVE", displayName);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String roomCode = (String) session.getAttributes().get("roomCode");
        String displayName = (String) session.getAttributes().get("displayName");
        String role = (String) session.getAttributes().get("role");

        try {
            WsMessage incoming = objectMapper.readValue(message.getPayload(), WsMessage.class);
            if (incoming.getType() == null) {
                return;
            }

            switch (incoming.getType()) {
                case "CHAT" -> handleChat(roomCode, displayName, incoming);
                case "CHAT_DELETE" -> handleChatDelete(roomCode, displayName, role, incoming);
                case "CODE_UPDATE", "FILE_SYNC" -> broadcastExceptSender(roomCode, session, incoming, displayName);
                case "WHITEBOARD_DRAW" -> {
                    if (incoming.getPayload() != null) {
                        roomWhiteboardHistory
                                .computeIfAbsent(roomCode, k -> new CopyOnWriteArrayList<>())
                                .add(incoming.getPayload());
                    }
                    broadcastExceptSender(roomCode, session, incoming, displayName);
                }
                case "WHITEBOARD_CLEAR" -> {
                    roomWhiteboardHistory.remove(roomCode);
                    broadcastExceptSender(roomCode, session, incoming, displayName);
                }
                case "WHITEBOARD_UNDO" -> {
                    handleWhiteboardUndo(roomCode, incoming);
                    broadcastExceptSender(roomCode, session, incoming, displayName);
                }
                case "WHITEBOARD_REDO" -> {
                    handleWhiteboardRedo(roomCode, incoming);
                    broadcastExceptSender(roomCode, session, incoming, displayName);
                }
                case "CODE_RUN_START" -> handleCodeRunStart(session, incoming);
                case "CODE_RUN_INPUT" -> handleCodeRunInput(session, incoming);
                case "CODE_RUN_STOP" -> codeExecutionService.stopRun(session.getId());
                default -> log.debug("Ignoring unknown WS message type: {}", incoming.getType());
            }
        } catch (IOException ex) {
            log.warn("Failed to parse WebSocket message in room {}: {}", roomCode, ex.getMessage());
        }
    }

    private void handleCodeRunStart(WebSocketSession session, WsMessage incoming) {
        if (incoming.getPayload() == null) {
            return;
        }
        Object fileNameObj = incoming.getPayload().get("fileName");
        Object contentObj = incoming.getPayload().get("content");
        if (!(fileNameObj instanceof String fileName) || !(contentObj instanceof String content)) {
            return;
        }

        codeExecutionService.startInteractiveRun(
                session.getId(),
                fileName,
                content,
                output -> sendSafely(session, writeJson(WsMessage.builder()
                        .type("CODE_RUN_OUTPUT")
                        .payload(Map.of("text", output))
                        .build())),
                exitCode -> sendSafely(session, writeJson(WsMessage.builder()
                        .type("CODE_RUN_END")
                        .payload(Map.of("exitCode", exitCode))
                        .build()))
        );
    }

    private void handleCodeRunInput(WebSocketSession session, WsMessage incoming) {
        if (incoming.getPayload() == null) {
            return;
        }
        Object inputObj = incoming.getPayload().get("input");
        if (inputObj instanceof String input) {
            codeExecutionService.sendInput(session.getId(), input);
        }
    }

    private void handleChat(String roomCode, String displayName, WsMessage incoming) {
        Object text = incoming.getPayload() != null ? incoming.getPayload().get("message") : null;
        if (text == null || text.toString().isBlank()) {
            return;
        }

        Optional<Room> room = roomService.findEntityByCodeOptional(roomCode);
        String sender = incoming.getSender() != null ? incoming.getSender() : displayName;
        ChatMessage saved = room.map(r -> chatService.saveMessage(r, sender, text.toString())).orElse(null);

        Map<String, Object> payload = new HashMap<>();
        payload.put("id", saved != null ? saved.getId() : null);
        payload.put("message", text.toString());
        payload.put("timestamp", (saved != null ? saved.getTimestamp() : LocalDateTime.now())
                .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));

        WsMessage outgoing = WsMessage.builder()
                .type("CHAT")
                .sender(sender)
                .payload(payload)
                .build();

        broadcastToRoom(roomCode, outgoing);
    }

    private void handleChatDelete(String roomCode, String displayName, String role, WsMessage incoming) {
        if (incoming.getPayload() == null || !(incoming.getPayload().get("id") instanceof Number idNum)) {
            return;
        }
        Long messageId = idNum.longValue();
        ChatMessage msg = chatService.findById(messageId);

        if (msg != null && ("ADMIN".equals(role) || msg.getSender().equals(displayName))) {
            chatService.deleteMessage(messageId, role);
            WsMessage outgoing = WsMessage.builder()
                    .type("CHAT_DELETE")
                    .sender(displayName)
                    .payload(Map.of("id", messageId, "deletedByRole", role))
                    .build();
            broadcastToRoom(roomCode, outgoing);
        }
    }

    private void broadcastExceptSender(String roomCode, WebSocketSession sender, WsMessage incoming, String displayName) {
        if (incoming.getSender() == null) {
            incoming.setSender(displayName);
        }
        String json = writeJson(incoming);
        if (json == null) {
            return;
        }
        for (WebSocketSession s : roomSessions.getOrDefault(roomCode, Set.of())) {
            if (s.isOpen() && !s.getId().equals(sender.getId())) {
                sendSafely(s, json);
            }
        }
    }

    private void broadcastPresence(String roomCode, String eventType, String displayName) {
        List<ParticipantResponse> participants = presenceService.getParticipants(roomCode);

        WsMessage presenceMessage = WsMessage.builder()
                .type("PRESENCE")
                .sender(displayName)
                .payload(Map.of(
                        "event", eventType,
                        "displayName", displayName,
                        "participants", participants,
                        "count", participants.size()
                ))
                .build();

        broadcastToRoom(roomCode, presenceMessage);
    }

    public void broadcastToRoom(String roomCode, WsMessage message) {
        String json = writeJson(message);
        if (json == null) {
            return;
        }
        for (WebSocketSession s : roomSessions.getOrDefault(roomCode, Set.of())) {
            sendSafely(s, json);
        }
    }

    public void kickParticipant(String roomCode, String displayName) {
        String normalized = roomCode.trim().toUpperCase();
        Set<WebSocketSession> sessions = roomSessions.get(normalized);
        if (sessions != null) {
            List<WebSocketSession> targets = sessions.stream()
                    .filter(s -> displayName.equals(s.getAttributes().get("displayName")))
                    .toList();
            for (WebSocketSession s : targets) {
                s.getAttributes().put("kicked", true);
                sendSafely(s, writeJson(WsMessage.builder()
                        .type("KICKED")
                        .sender("SYSTEM")
                        .payload(Map.of("reason", "You have been removed from the classroom by the admin."))
                        .build()));
                sessions.remove(s);
                presenceService.removeParticipant(normalized, s);
                codeExecutionService.stopRun(s.getId());
                try {
                    s.close(CloseStatus.NORMAL);
                } catch (IOException e) {
                    log.warn("Error closing kicked session: {}", e.getMessage());
                }
            }
            if (sessions.isEmpty()) {
                roomSessions.remove(normalized);
            }
        }

        if (presenceService.getParticipants(normalized).isEmpty()) {
            roomService.markRoomAsEmpty(normalized);
        } else {
            broadcastPresence(normalized, "LEAVE", displayName);
        }
    }

    @SuppressWarnings("unchecked")
    private void handleWhiteboardUndo(String roomCode, WsMessage incoming) {
        if (incoming.getPayload() == null) {
            return;
        }
        Object strokeIdObj = incoming.getPayload().get("strokeId");
        if (!(strokeIdObj instanceof String strokeId)) {
            return;
        }
        List<Map<String, Object>> history = roomWhiteboardHistory.get(roomCode);
        if (history != null) {
            history.removeIf(evt -> strokeId.equals(evt.get("strokeId")));
        }
    }

    @SuppressWarnings("unchecked")
    private void handleWhiteboardRedo(String roomCode, WsMessage incoming) {
        if (incoming.getPayload() == null) {
            return;
        }
        Object eventsObj = incoming.getPayload().get("events");
        if (eventsObj instanceof List<?> eventsList) {
            List<Map<String, Object>> history = roomWhiteboardHistory
                    .computeIfAbsent(roomCode, k -> new CopyOnWriteArrayList<>());
            for (Object item : eventsList) {
                if (item instanceof Map<?, ?> map) {
                    history.add((Map<String, Object>) map);
                }
            }
        }
    }

    public void broadcastRoomDeleted(String roomCode) {
        String normalized = roomCode.trim().toUpperCase();
        roomWhiteboardHistory.remove(normalized);
        broadcastToRoom(normalized, WsMessage.builder()
                .type("ROOM_DELETED")
                .sender("SYSTEM")
                .build());

        for (WebSocketSession s : roomSessions.getOrDefault(normalized, Set.of())) {
            try {
                s.close();
            } catch (IOException e) {
                log.warn("Error closing session for deleted room: {}", e.getMessage());
            }
        }
        roomSessions.remove(normalized);
    }

    private void sendSafely(WebSocketSession session, String json) {
        if (json == null) {
            return;
        }
        try {
            if (session.isOpen()) {
                session.sendMessage(new TextMessage(json));
            }
        } catch (IOException ex) {
            log.warn("Failed to send WebSocket message to session {}: {}", session.getId(), ex.getMessage());
        }
    }

    private String writeJson(WsMessage message) {
        try {
            return objectMapper.writeValueAsString(message);
        } catch (IOException ex) {
            log.warn("Failed to serialize WebSocket message: {}", ex.getMessage());
            return null;
        }
    }

    private String extractRoomCode(WebSocketSession session) {
        String path = session.getUri() != null ? session.getUri().getPath() : "";
        String[] segments = path.split("/");
        return segments.length > 0 ? segments[segments.length - 1].toUpperCase() : "UNKNOWN";
    }

    private String extractQueryParam(WebSocketSession session, String key, String fallback) {
        if (session.getUri() == null) {
            return fallback;
        }
        List<String> values = UriComponentsBuilder.fromUri(session.getUri())
                .build()
                .getQueryParams()
                .get(key);
        if (values == null || values.isEmpty() || values.get(0).isBlank()) {
            return fallback;
        }
        try {
            return URLDecoder.decode(values.get(0), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return values.get(0);
        }
    }
}
