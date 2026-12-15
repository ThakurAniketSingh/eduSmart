package com.edusmart.repository;

import com.edusmart.model.Room;
import com.edusmart.model.RoomMember;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe in-memory store for room members and their permissions.
 */
@Repository
public class RoomMemberRepository {

    private final Map<String, List<RoomMember>> membersByRoom = new ConcurrentHashMap<>();
    private final AtomicLong idSequence = new AtomicLong(1);

    public RoomMember save(RoomMember member) {
        String roomCode = member.getRoom().getRoomCode();
        List<RoomMember> members = membersByRoom.computeIfAbsent(roomCode, k -> new CopyOnWriteArrayList<>());
        if (member.getId() == null) {
            member.setId(idSequence.getAndIncrement());
        }
        if (member.getJoinedAt() == null) {
            member.setJoinedAt(LocalDateTime.now());
        }
        if (!members.contains(member)) {
            members.add(member);
        }
        return member;
    }

    public void saveAll(List<RoomMember> members) {
        for (RoomMember member : members) {
            save(member);
        }
    }

    public List<RoomMember> findByRoomOrderByJoinedAtAsc(Room room) {
        return membersByRoom.getOrDefault(room.getRoomCode(), List.of()).stream()
                .sorted(Comparator.comparing(RoomMember::getJoinedAt).thenComparing(RoomMember::getId))
                .toList();
    }

    public List<RoomMember> findByRoomAndRole(Room room, RoomMember.MemberRole role) {
        return membersByRoom.getOrDefault(room.getRoomCode(), List.of()).stream()
                .filter(m -> m.getRole() == role)
                .toList();
    }

    public Optional<RoomMember> findByRoomAndDisplayName(Room room, String displayName) {
        return membersByRoom.getOrDefault(room.getRoomCode(), List.of()).stream()
                .filter(m -> m.getDisplayName().equals(displayName))
                .findFirst();
    }

    public void deleteByRoom(Room room) {
        if (room != null && room.getRoomCode() != null) {
            membersByRoom.remove(room.getRoomCode());
        }
    }

    public void deleteByRoomAndDisplayName(Room room, String displayName) {
        if (room != null && room.getRoomCode() != null) {
            List<RoomMember> members = membersByRoom.get(room.getRoomCode());
            if (members != null) {
                members.removeIf(m -> m.getDisplayName().equals(displayName));
            }
        }
    }
}
