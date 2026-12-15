package com.edusmart.service;

import com.edusmart.dto.ParticipantResponse;
import com.edusmart.model.Room;
import com.edusmart.model.RoomMember;
import com.edusmart.repository.RoomMemberRepository;
import com.edusmart.repository.RoomRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.WebSocketSession;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks who is currently connected to each room via WebSocket.
 */
@Service
public class PresenceService {

    /** roomCode -> (sessionId -> participant info) */
    private final Map<String, Map<String, Participant>> roomSessions = new ConcurrentHashMap<>();

    private final RoomMemberRepository roomMemberRepository;
    private final RoomRepository roomRepository;

    public PresenceService(RoomMemberRepository roomMemberRepository, RoomRepository roomRepository) {
        this.roomMemberRepository = roomMemberRepository;
        this.roomRepository = roomRepository;
    }

    public record Participant(String sessionId, String displayName, String role) {
    }

    public void addParticipant(String roomCode, WebSocketSession session, String displayName, String role) {
        Map<String, Participant> sessions = roomSessions.computeIfAbsent(roomCode, code -> new ConcurrentHashMap<>());
        // Clean up stale sessions for the same displayName (e.g. rapid page refresh / reconnect)
        sessions.values().removeIf(p -> p.displayName().equalsIgnoreCase(displayName) && !p.sessionId().equals(session.getId()));
        sessions.put(session.getId(), new Participant(session.getId(), displayName, role));
    }

    public void removeParticipant(String roomCode, WebSocketSession session) {
        Map<String, Participant> sessions = roomSessions.get(roomCode);
        if (sessions != null) {
            sessions.remove(session.getId());
            if (sessions.isEmpty()) {
                roomSessions.remove(roomCode);
            }
        }
    }

    public List<ParticipantResponse> getParticipants(String roomCode) {
        Map<String, Participant> sessions = roomSessions.getOrDefault(roomCode, Map.of());
        Room room = roomRepository.findByRoomCode(roomCode).orElse(null);

        Map<String, Participant> uniqueByName = new LinkedHashMap<>();
        for (Participant p : sessions.values()) {
            uniqueByName.putIfAbsent(p.displayName(), p);
        }

        return uniqueByName.values().stream()
                .map(p -> {
                    boolean canDraw = true, canCreateFile = true, canEditFile = true, canDeleteFile = true;
                    if (room != null && !"ADMIN".equals(p.role())) {
                        RoomMember member = roomMemberRepository.findByRoomAndDisplayName(room, p.displayName()).orElse(null);
                        if (member != null) {
                            canDraw = member.isCanDraw();
                            canCreateFile = member.isCanCreateFile();
                            canEditFile = member.isCanEditFile();
                            canDeleteFile = member.isCanDeleteFile();
                        }
                    }
                    return ParticipantResponse.builder()
                            .displayName(p.displayName())
                            .role(p.role())
                            .online(true)
                            .canDraw(canDraw)
                            .canCreateFile(canCreateFile)
                            .canEditFile(canEditFile)
                            .canDeleteFile(canDeleteFile)
                            .build();
                })
                .toList();
    }

    public Collection<Participant> getParticipantValues(String roomCode) {
        return roomSessions.getOrDefault(roomCode, Map.of()).values();
    }
}
