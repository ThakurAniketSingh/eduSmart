package com.edusmart.service;

import com.edusmart.dto.CreateRoomRequest;
import com.edusmart.dto.FileRequest;
import com.edusmart.dto.FileResponse;
import com.edusmart.dto.JoinRoomRequest;
import com.edusmart.dto.RoomResponse;
import com.edusmart.dto.UpdatePermissionsRequest;
import com.edusmart.exception.DuplicateFileNameException;
import com.edusmart.exception.RoomNotFoundException;
import com.edusmart.model.ChatMessage;
import com.edusmart.model.Room;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class FileAndChatServiceTest {

    @Autowired
    private RoomService roomService;

    @Autowired
    private FileService fileService;

    @Autowired
    private ChatService chatService;

    @Test
    void fileCrudAndDuplicateCheckWorkInMemory() {
        RoomResponse createdRoom = createTestRoom("Teacher", "Java 101");
        Room room = roomService.findEntityByCode(createdRoom.getRoomCode());

        FileRequest req = new FileRequest();
        req.setFileName("Main.java");
        req.setContent("class Main {}");

        FileResponse saved = fileService.createFile(room, req);
        assertNotNull(saved.getId());
        assertEquals("Main.java", saved.getFileName());

        assertThrows(DuplicateFileNameException.class, () -> fileService.createFile(room, req));

        FileRequest updateReq = new FileRequest();
        updateReq.setFileName("Main.java");
        updateReq.setContent("class Main { int x = 1; }");
        FileResponse updated = fileService.updateFile(saved.getId(), updateReq);
        assertEquals("class Main { int x = 1; }", updated.getContent());

        List<FileResponse> files = fileService.listFiles(room);
        assertEquals(1, files.size());

        fileService.deleteFile(saved.getId());
        assertTrue(fileService.listFiles(room).isEmpty());
    }

    @Test
    void chatPermissionsAndDeleteRoomWorkInMemory() {
        RoomResponse createdRoom = createTestRoom("Instructor", "DSA");
        String code = createdRoom.getRoomCode();

        JoinRoomRequest joinReq = new JoinRoomRequest();
        joinReq.setDisplayName("Alice");
        joinReq.setRoomCode(code);
        roomService.joinRoom(joinReq);
        // Joining again with same name should not create duplicate members
        roomService.joinRoom(joinReq);
        assertEquals(2, roomService.getParticipants(code).size());

        UpdatePermissionsRequest perms = new UpdatePermissionsRequest(true, true, false, false);
        roomService.updatePermissions(code, "Alice", perms);
        var alice = roomService.getParticipants(code).stream()
                .filter(p -> p.getDisplayName().equals("Alice"))
                .findFirst()
                .orElseThrow();
        assertTrue(alice.isCanDraw());
        assertTrue(alice.isCanCreateFile());
        assertFalse(alice.isCanEditFile());

        Room room = roomService.findEntityByCode(code);
        ChatMessage msg = chatService.saveMessage(room, "Alice", "Hello!");
        assertEquals(1, chatService.getHistory(room).size());

        chatService.deleteMessage(msg.getId(), "ADMIN");
        assertTrue(chatService.getHistory(room).get(0).isDeleted());

        // Kick Alice and verify admin cannot be kicked
        roomService.kickParticipant(code, "Alice");
        assertEquals(1, roomService.getParticipants(code).size());
        assertThrows(IllegalArgumentException.class, () -> roomService.kickParticipant(code, "Instructor"));

        roomService.deleteRoom(code);
        assertThrows(RoomNotFoundException.class, () -> roomService.getRoomByCode(code));
    }

    private RoomResponse createTestRoom(String admin, String name) {
        CreateRoomRequest req = new CreateRoomRequest();
        req.setAdminName(admin);
        req.setRoomName(name);
        return roomService.createRoom(req);
    }
}
