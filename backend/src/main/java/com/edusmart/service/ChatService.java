package com.edusmart.service;

import com.edusmart.dto.ChatMessageResponse;
import com.edusmart.model.ChatMessage;
import com.edusmart.model.Room;
import com.edusmart.repository.ChatMessageRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Manages room chat messages in memory so late joiners and reconnects get chat history.
 */
@Service
public class ChatService {

    private final ChatMessageRepository chatMessageRepository;

    public ChatService(ChatMessageRepository chatMessageRepository) {
        this.chatMessageRepository = chatMessageRepository;
    }

    public ChatMessage saveMessage(Room room, String sender, String message) {
        ChatMessage chatMessage = ChatMessage.builder()
                .room(room)
                .sender(sender)
                .message(message)
                .build();
        return chatMessageRepository.save(chatMessage);
    }

    public List<ChatMessageResponse> getHistory(Room room) {
        return chatMessageRepository.findByRoomOrderByTimestampAsc(room).stream()
                .map(m -> ChatMessageResponse.builder()
                        .id(m.getId())
                        .sender(m.getSender())
                        .message(m.getMessage())
                        .timestamp(m.getTimestamp())
                        .isDeleted(m.isDeleted())
                        .deletedByRole(m.getDeletedByRole())
                        .build())
                .toList();
    }

    public ChatMessage findById(Long id) {
        return chatMessageRepository.findById(id).orElse(null);
    }

    public void deleteMessage(Long id, String role) {
        chatMessageRepository.findById(id).ifPresent(msg -> {
            msg.setDeleted(true);
            msg.setDeletedByRole(role);
            chatMessageRepository.save(msg);
        });
    }
}
