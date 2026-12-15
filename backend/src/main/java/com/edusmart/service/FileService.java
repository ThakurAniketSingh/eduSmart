package com.edusmart.service;

import com.edusmart.dto.FileRequest;
import com.edusmart.dto.FileResponse;
import com.edusmart.exception.DuplicateFileNameException;
import com.edusmart.exception.FileNotFoundInRoomException;
import com.edusmart.model.Room;
import com.edusmart.model.RoomFile;
import com.edusmart.repository.RoomFileRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Manages the source files that live inside a room: create, list, update, delete.
 */
@Service
public class FileService {

    private final RoomFileRepository roomFileRepository;

    public FileService(RoomFileRepository roomFileRepository) {
        this.roomFileRepository = roomFileRepository;
    }

    public List<FileResponse> listFiles(Room room) {
        return roomFileRepository.findByRoomOrderByCreatedAtAsc(room).stream()
                .map(this::toResponse)
                .toList();
    }

    public FileResponse createFile(Room room, FileRequest request) {
        String fileName = request.getFileName().trim();

        if (roomFileRepository.existsByRoomAndFileName(room, fileName)) {
            throw new DuplicateFileNameException("A file named \"" + fileName + "\" already exists in this room.");
        }

        RoomFile file = RoomFile.builder()
                .room(room)
                .fileName(fileName)
                .content(request.getContent() == null ? "" : request.getContent())
                .build();

        return toResponse(roomFileRepository.save(file));
    }

    public FileResponse updateFile(Long fileId, FileRequest request) {
        RoomFile file = getFileOrThrow(fileId);

        if (request.getFileName() != null && !request.getFileName().isBlank()) {
            String newName = request.getFileName().trim();
            if (!newName.equals(file.getFileName())
                    && roomFileRepository.existsByRoomAndFileName(file.getRoom(), newName)) {
                throw new DuplicateFileNameException("A file named \"" + newName + "\" already exists in this room.");
            }
            file.setFileName(newName);
        }

        if (request.getContent() != null) {
            file.setContent(request.getContent());
        }

        return toResponse(roomFileRepository.save(file));
    }

    public void deleteFile(Long fileId) {
        RoomFile file = getFileOrThrow(fileId);
        roomFileRepository.delete(file);
    }

    public RoomFile getFileOrThrow(Long fileId) {
        return roomFileRepository.findById(fileId)
                .orElseThrow(() -> new FileNotFoundInRoomException("File not found: " + fileId));
    }

    private FileResponse toResponse(RoomFile file) {
        return FileResponse.builder()
                .id(file.getId())
                .fileName(file.getFileName())
                .content(file.getContent())
                .createdAt(file.getCreatedAt())
                .updatedAt(file.getUpdatedAt())
                .build();
    }
}
