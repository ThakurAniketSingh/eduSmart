package com.edusmart.repository;

import com.edusmart.model.ChatMessage;
import com.edusmart.model.Room;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe in-memory store for room chat messages.
 */
@Repository
public class ChatMessageRepository {

    private final Map<Long, ChatMessage> messagesById = new ConcurrentHashMap<>();
    private final AtomicLong idSequence = new AtomicLong(1);

    public ChatMessage save(ChatMessage message) {
        if (message.getId() == null) {
            message.setId(idSequence.getAndIncrement());
        }
        if (message.getTimestamp() == null) {
            message.setTimestamp(LocalDateTime.now());
        }
        messagesById.put(message.getId(), message);
        return message;
    }

    public Optional<ChatMessage> findById(Long id) {
        return Optional.ofNullable(messagesById.get(id));
    }

    public List<ChatMessage> findByRoomOrderByTimestampAsc(Room room) {
        return messagesById.values().stream()
                .filter(m -> m.getRoom() != null && room != null && m.getRoom().getRoomCode().equals(room.getRoomCode()))
                .sorted(Comparator.comparing(ChatMessage::getTimestamp).thenComparing(ChatMessage::getId))
                .toList();
    }

    public void deleteByRoom(Room room) {
        if (room != null && room.getRoomCode() != null) {
            messagesById.values().removeIf(m -> m.getRoom() != null && m.getRoom().getRoomCode().equals(room.getRoomCode()));
        }
    }
}
