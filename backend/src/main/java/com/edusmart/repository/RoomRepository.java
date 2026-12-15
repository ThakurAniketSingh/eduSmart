package com.edusmart.repository;

import com.edusmart.model.Room;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe in-memory store for collaborative classrooms.
 */
@Repository
public class RoomRepository {

    private final Map<String, Room> roomsByCode = new ConcurrentHashMap<>();
    private final AtomicLong idSequence = new AtomicLong(1);

    public Room save(Room room) {
        if (room.getId() == null) {
            room.setId(idSequence.getAndIncrement());
        }
        if (room.getCreatedAt() == null) {
            room.setCreatedAt(LocalDateTime.now());
        }
        roomsByCode.put(room.getRoomCode().toUpperCase(), room);
        return room;
    }

    public Optional<Room> findByRoomCode(String roomCode) {
        if (roomCode == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(roomsByCode.get(roomCode.toUpperCase()));
    }

    public boolean existsByRoomCode(String roomCode) {
        return roomCode != null && roomsByCode.containsKey(roomCode.toUpperCase());
    }

    public List<Room> findByLastEmptyAtBefore(LocalDateTime time) {
        return roomsByCode.values().stream()
                .filter(r -> r.getLastEmptyAt() != null && r.getLastEmptyAt().isBefore(time))
                .toList();
    }

    public void delete(Room room) {
        if (room != null && room.getRoomCode() != null) {
            roomsByCode.remove(room.getRoomCode().toUpperCase());
        }
    }
}
