package com.edusmart.controller;

import com.edusmart.dto.CreateRoomRequest;
import com.edusmart.dto.JoinRoomRequest;
import com.edusmart.dto.ParticipantResponse;
import com.edusmart.dto.RoomResponse;
import com.edusmart.dto.UpdatePermissionsRequest;
import com.edusmart.service.RoomService;
import com.edusmart.websocket.RoomWebSocketHandler;
import com.edusmart.websocket.WsMessage;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private static final Logger log = LoggerFactory.getLogger(RoomController.class);

    private final RoomService roomService;
    private final RoomWebSocketHandler roomWebSocketHandler;

    public RoomController(RoomService roomService, RoomWebSocketHandler roomWebSocketHandler) {
        this.roomService = roomService;
        this.roomWebSocketHandler = roomWebSocketHandler;
    }

    @PostMapping
    public ResponseEntity<RoomResponse> createRoom(@Valid @RequestBody CreateRoomRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roomService.createRoom(request));
    }

    @PostMapping("/join")
    public ResponseEntity<RoomResponse> joinRoom(@Valid @RequestBody JoinRoomRequest request) {
        return ResponseEntity.ok(roomService.joinRoom(request));
    }

    @GetMapping("/{roomCode}")
    public ResponseEntity<RoomResponse> getRoom(@PathVariable String roomCode) {
        return ResponseEntity.ok(roomService.getRoomByCode(roomCode));
    }

    @GetMapping("/{roomCode}/participants")
    public ResponseEntity<List<ParticipantResponse>> getParticipants(@PathVariable String roomCode) {
        return ResponseEntity.ok(roomService.getParticipants(roomCode));
    }

    @DeleteMapping("/{roomCode}")
    public ResponseEntity<Void> deleteRoom(@PathVariable String roomCode) {
        roomWebSocketHandler.broadcastRoomDeleted(roomCode);
        roomService.deleteRoom(roomCode);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{roomCode}/participants/{displayName}/permissions")
    public ResponseEntity<Void> updatePermissions(
            @PathVariable String roomCode,
            @PathVariable String displayName,
            @RequestBody UpdatePermissionsRequest request) {
        roomService.updatePermissions(roomCode, displayName, request);

        Map<String, Object> payload = buildPermissionPayload(request);
        payload.put("displayName", displayName);
        broadcastPermissionEvent(roomCode, "PERMISSIONS_UPDATED", payload);

        return ResponseEntity.ok().build();
    }

    @PutMapping("/{roomCode}/participants/global/permissions")
    public ResponseEntity<Void> updateGlobalPermissions(
            @PathVariable String roomCode,
            @RequestBody UpdatePermissionsRequest request) {
        roomService.updateGlobalPermissions(roomCode, request);

        broadcastPermissionEvent(roomCode, "GLOBAL_PERMISSIONS_UPDATED", buildPermissionPayload(request));

        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{roomCode}/participants/{displayName}")
    public ResponseEntity<Void> kickParticipant(
            @PathVariable String roomCode,
            @PathVariable String displayName) {
        roomService.kickParticipant(roomCode, displayName);
        roomWebSocketHandler.kickParticipant(roomCode, displayName);
        return ResponseEntity.noContent().build();
    }

    private Map<String, Object> buildPermissionPayload(UpdatePermissionsRequest request) {
        Map<String, Object> payload = new HashMap<>();
        if (request.isCanDraw() != null) payload.put("canDraw", request.isCanDraw());
        if (request.isCanCreateFile() != null) payload.put("canCreateFile", request.isCanCreateFile());
        if (request.isCanEditFile() != null) payload.put("canEditFile", request.isCanEditFile());
        if (request.isCanDeleteFile() != null) payload.put("canDeleteFile", request.isCanDeleteFile());
        return payload;
    }

    private void broadcastPermissionEvent(String roomCode, String eventType, Map<String, Object> payload) {
        try {
            WsMessage message = WsMessage.builder()
                    .type(eventType)
                    .sender("SYSTEM")
                    .payload(payload)
                    .build();
            roomWebSocketHandler.broadcastToRoom(roomCode, message);
        } catch (Exception e) {
            log.error("Failed to broadcast {} event", eventType, e);
        }
    }
}
