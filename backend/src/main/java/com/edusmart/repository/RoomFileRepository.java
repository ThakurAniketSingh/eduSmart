package com.edusmart.repository;

import com.edusmart.model.Room;
import com.edusmart.model.RoomFile;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe in-memory store for code files within rooms.
 */
@Repository
public class RoomFileRepository {

    private final Map<Long, RoomFile> filesById = new ConcurrentHashMap<>();
    private final AtomicLong idSequence = new AtomicLong(1);

    public RoomFile save(RoomFile file) {
        LocalDateTime now = LocalDateTime.now();
        if (file.getId() == null) {
            file.setId(idSequence.getAndIncrement());
        }
        if (file.getCreatedAt() == null) {
            file.setCreatedAt(now);
        }
        file.setUpdatedAt(now);
        filesById.put(file.getId(), file);
        return file;
    }

    public Optional<RoomFile> findById(Long id) {
        return Optional.ofNullable(filesById.get(id));
    }

    public List<RoomFile> findByRoomOrderByCreatedAtAsc(Room room) {
        return filesById.values().stream()
                .filter(f -> sameRoom(f.getRoom(), room))
                .sorted(Comparator.comparing(RoomFile::getCreatedAt).thenComparing(RoomFile::getId))
                .toList();
    }

    public boolean existsByRoomAndFileName(Room room, String fileName) {
        return filesById.values().stream()
                .anyMatch(f -> sameRoom(f.getRoom(), room) && f.getFileName().equals(fileName));
    }

    public void delete(RoomFile file) {
        if (file != null && file.getId() != null) {
            filesById.remove(file.getId());
        }
    }

    public void deleteByRoom(Room room) {
        filesById.values().removeIf(f -> sameRoom(f.getRoom(), room));
    }

    private boolean sameRoom(Room a, Room b) {
        return a != null && b != null && a.getRoomCode().equals(b.getRoomCode());
    }
}
