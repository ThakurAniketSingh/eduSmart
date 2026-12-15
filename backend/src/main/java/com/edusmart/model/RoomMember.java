package com.edusmart.model;

import java.time.LocalDateTime;

/**
 * Tracks a user who joined a room along with their role and classroom permissions.
 */
public class RoomMember {

    private Long id;
    private Room room;
    private String displayName;
    private MemberRole role;
    private LocalDateTime joinedAt;
    private boolean canDraw;
    private boolean canCreateFile;
    private boolean canEditFile;
    private boolean canDeleteFile;

    public enum MemberRole {
        ADMIN,
        USER
    }

    public RoomMember() {
    }

    public RoomMember(Long id, Room room, String displayName, MemberRole role, LocalDateTime joinedAt,
                      boolean canDraw, boolean canCreateFile, boolean canEditFile, boolean canDeleteFile) {
        this.id = id;
        this.room = room;
        this.displayName = displayName;
        this.role = role;
        this.joinedAt = joinedAt;
        this.canDraw = canDraw;
        this.canCreateFile = canCreateFile;
        this.canEditFile = canEditFile;
        this.canDeleteFile = canDeleteFile;
    }

    public Long getId() { return id; }
    public Room getRoom() { return room; }
    public String getDisplayName() { return displayName; }
    public MemberRole getRole() { return role; }
    public LocalDateTime getJoinedAt() { return joinedAt; }
    public boolean isCanDraw() { return canDraw; }
    public boolean isCanCreateFile() { return canCreateFile; }
    public boolean isCanEditFile() { return canEditFile; }
    public boolean isCanDeleteFile() { return canDeleteFile; }

    public void setId(Long id) { this.id = id; }
    public void setRoom(Room room) { this.room = room; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public void setRole(MemberRole role) { this.role = role; }
    public void setJoinedAt(LocalDateTime joinedAt) { this.joinedAt = joinedAt; }
    public void setCanDraw(boolean canDraw) { this.canDraw = canDraw; }
    public void setCanCreateFile(boolean canCreateFile) { this.canCreateFile = canCreateFile; }
    public void setCanEditFile(boolean canEditFile) { this.canEditFile = canEditFile; }
    public void setCanDeleteFile(boolean canDeleteFile) { this.canDeleteFile = canDeleteFile; }

    public static RoomMemberBuilder builder() { return new RoomMemberBuilder(); }

    public static class RoomMemberBuilder {
        private Long id;
        private Room room;
        private String displayName;
        private MemberRole role;
        private LocalDateTime joinedAt;
        private boolean canDraw;
        private boolean canCreateFile;
        private boolean canEditFile;
        private boolean canDeleteFile;

        public RoomMemberBuilder id(Long id) { this.id = id; return this; }
        public RoomMemberBuilder room(Room room) { this.room = room; return this; }
        public RoomMemberBuilder displayName(String displayName) { this.displayName = displayName; return this; }
        public RoomMemberBuilder role(MemberRole role) { this.role = role; return this; }
        public RoomMemberBuilder joinedAt(LocalDateTime joinedAt) { this.joinedAt = joinedAt; return this; }
        public RoomMemberBuilder canDraw(boolean canDraw) { this.canDraw = canDraw; return this; }
        public RoomMemberBuilder canCreateFile(boolean canCreateFile) { this.canCreateFile = canCreateFile; return this; }
        public RoomMemberBuilder canEditFile(boolean canEditFile) { this.canEditFile = canEditFile; return this; }
        public RoomMemberBuilder canDeleteFile(boolean canDeleteFile) { this.canDeleteFile = canDeleteFile; return this; }

        public RoomMember build() {
            return new RoomMember(id, room, displayName, role, joinedAt, canDraw, canCreateFile, canEditFile, canDeleteFile);
        }
    }
}
