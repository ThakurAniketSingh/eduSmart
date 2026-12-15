package com.edusmart.service;

import com.edusmart.dto.CreateRoomRequest;
import com.edusmart.dto.JoinRoomRequest;
import com.edusmart.dto.ParticipantResponse;
import com.edusmart.dto.RoomResponse;
import com.edusmart.dto.UpdatePermissionsRequest;
import com.edusmart.exception.RoomNotFoundException;
import com.edusmart.model.Room;
import com.edusmart.model.RoomMember;
import com.edusmart.repository.ChatMessageRepository;
import com.edusmart.repository.RoomFileRepository;
import com.edusmart.repository.RoomMemberRepository;
import com.edusmart.repository.RoomRepository;
import com.edusmart.util.RoomCodeGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Handles classroom creation, joining, permissions, and stale-room cleanup.
 */
@Service
public class RoomService {

    private static final Logger log = LoggerFactory.getLogger(RoomService.class);

    private final RoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final RoomFileRepository roomFileRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final PresenceService presenceService;

    public RoomService(RoomRepository roomRepository,
                       RoomMemberRepository roomMemberRepository,
                       RoomFileRepository roomFileRepository,
                       ChatMessageRepository chatMessageRepository,
                       PresenceService presenceService) {
        this.roomRepository = roomRepository;
        this.roomMemberRepository = roomMemberRepository;
        this.roomFileRepository = roomFileRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.presenceService = presenceService;
    }

    public RoomResponse createRoom(CreateRoomRequest request) {
        String roomCode = generateUniqueRoomCode();

        Room room = Room.builder()
                .roomCode(roomCode)
                .roomName(request.getRoomName().trim())
                .adminName(request.getAdminName().trim())
                .active(true)
                .build();
        room = roomRepository.save(room);

        roomMemberRepository.save(RoomMember.builder()
                .room(room)
                .displayName(room.getAdminName())
                .role(RoomMember.MemberRole.ADMIN)
                .canDraw(true)
                .canCreateFile(true)
                .canEditFile(true)
                .canDeleteFile(true)
                .build());

        return toResponse(room);
    }

    public RoomResponse joinRoom(JoinRoomRequest request) {
        Room room = findEntityByCode(request.getRoomCode());
        String displayName = request.getDisplayName().trim();

        if (roomMemberRepository.findByRoomAndDisplayName(room, displayName).isEmpty()) {
            roomMemberRepository.save(RoomMember.builder()
                    .room(room)
                    .displayName(displayName)
                    .role(RoomMember.MemberRole.USER)
                    .build());
        }

        return toResponse(room);
    }

    public RoomResponse getRoomByCode(String roomCode) {
        return toResponse(findEntityByCode(roomCode));
    }

    public Room findEntityByCode(String roomCode) {
        return roomRepository.findByRoomCode(normalize(roomCode))
                .orElseThrow(() -> new RoomNotFoundException("No classroom found for room code: " + roomCode));
    }

    public Optional<Room> findEntityByCodeOptional(String roomCode) {
        return roomRepository.findByRoomCode(normalize(roomCode));
    }

    public List<ParticipantResponse> getParticipants(String roomCode) {
        Room room = findEntityByCode(roomCode);
        List<RoomMember> members = roomMemberRepository.findByRoomOrderByJoinedAtAsc(room);

        Set<String> onlineNames = presenceService.getParticipantValues(normalize(roomCode)).stream()
                .map(PresenceService.Participant::displayName)
                .collect(Collectors.toSet());

        return members.stream()
                .map(member -> ParticipantResponse.builder()
                        .displayName(member.getDisplayName())
                        .role(member.getRole().name())
                        .online(onlineNames.contains(member.getDisplayName()))
                        .canDraw(member.isCanDraw())
                        .canCreateFile(member.isCanCreateFile())
                        .canEditFile(member.isCanEditFile())
                        .canDeleteFile(member.isCanDeleteFile())
                        .build())
                .toList();
    }

    public void updatePermissions(String roomCode, String displayName, UpdatePermissionsRequest request) {
        Room room = findEntityByCode(roomCode);
        RoomMember member = roomMemberRepository.findByRoomAndDisplayName(room, displayName)
                .orElseThrow(() -> new IllegalArgumentException("Member not found: " + displayName));

        applyPermissions(member, request);
        roomMemberRepository.save(member);
    }

    public void updateGlobalPermissions(String roomCode, UpdatePermissionsRequest request) {
        Room room = findEntityByCode(roomCode);
        List<RoomMember> users = roomMemberRepository.findByRoomAndRole(room, RoomMember.MemberRole.USER);

        for (RoomMember user : users) {
            applyPermissions(user, request);
        }
        roomMemberRepository.saveAll(users);
    }

    public void kickParticipant(String roomCode, String displayName) {
        Room room = findEntityByCode(roomCode);
        RoomMember member = roomMemberRepository.findByRoomAndDisplayName(room, displayName)
                .orElseThrow(() -> new IllegalArgumentException("Member not found: " + displayName));

        if (member.getRole() == RoomMember.MemberRole.ADMIN) {
            throw new IllegalArgumentException("Cannot kick the admin.");
        }

        roomMemberRepository.deleteByRoomAndDisplayName(room, displayName);
        log.info("Admin kicked participant {} from room {}", displayName, room.getRoomCode());
    }

    public void markRoomAsEmpty(String roomCode) {
        roomRepository.findByRoomCode(normalize(roomCode)).ifPresent(room -> {
            room.setLastEmptyAt(LocalDateTime.now());
            roomRepository.save(room);
            log.info("Room {} marked as empty. Will be deleted if inactive for 30 minutes.", roomCode);
        });
    }

    public void markRoomAsActive(String roomCode) {
        roomRepository.findByRoomCode(normalize(roomCode)).ifPresent(room -> {
            if (room.getLastEmptyAt() != null) {
                room.setLastEmptyAt(null);
                roomRepository.save(room);
                log.info("Room {} became active again. Deletion cancelled.", roomCode);
            }
        });
    }

    @Scheduled(fixedRateString = "600000")
    public void cleanupStaleRooms() {
        LocalDateTime thirtyMinutesAgo = LocalDateTime.now().minusMinutes(30);
        List<Room> staleRooms = roomRepository.findByLastEmptyAtBefore(thirtyMinutesAgo);

        for (Room room : staleRooms) {
            removeRoomData(room);
            log.info("Deleted stale room: {}", room.getRoomCode());
        }
    }

    public void deleteRoom(String roomCode) {
        Room room = findEntityByCode(roomCode);
        removeRoomData(room);
        log.info("Admin deleted room: {}", room.getRoomCode());
    }

    private void removeRoomData(Room room) {
        roomFileRepository.deleteByRoom(room);
        roomMemberRepository.deleteByRoom(room);
        chatMessageRepository.deleteByRoom(room);
        roomRepository.delete(room);
    }

    private void applyPermissions(RoomMember member, UpdatePermissionsRequest request) {
        if (request.isCanDraw() != null) member.setCanDraw(request.isCanDraw());
        if (request.isCanCreateFile() != null) member.setCanCreateFile(request.isCanCreateFile());
        if (request.isCanEditFile() != null) member.setCanEditFile(request.isCanEditFile());
        if (request.isCanDeleteFile() != null) member.setCanDeleteFile(request.isCanDeleteFile());
    }

    private String generateUniqueRoomCode() {
        String code;
        int attempts = 0;
        do {
            code = RoomCodeGenerator.generate();
            attempts++;
        } while (roomRepository.existsByRoomCode(code) && attempts < 20);
        return code;
    }

    private String normalize(String roomCode) {
        return roomCode == null ? null : roomCode.trim().toUpperCase();
    }

    private RoomResponse toResponse(Room room) {
        return RoomResponse.builder()
                .id(room.getId())
                .roomCode(room.getRoomCode())
                .roomName(room.getRoomName())
                .adminName(room.getAdminName())
                .active(room.isActive())
                .createdAt(room.getCreatedAt())
                .build();
    }
}
