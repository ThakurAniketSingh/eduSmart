# eduSmart

**A real-time collaborative programming classroom.**

eduSmart lets an instructor create a temporary classroom and share a 6-character room code (`EDUxxx`). Students join with just a display name and that code—no accounts or passwords required. Everyone in the room can code together, run programs in an interactive terminal, draw on a shared whiteboard, and chat in real time.

---

## Features

- **Create & Join Classrooms** — Generate a 6-character room code (`EDUxxx`); participants join with a display name.
- **Live Presence** — Real-time participant list over WebSocket.
- **Collaborative Code Workspace** — Multi-file editor powered by Monaco Editor supporting `.java`, `.py`, `.js`, `.c`, `.cpp`, `.php`, and `.txt` files with real-time syncing, auto-save, and file download.
- **Interactive Code Execution** — Run code directly in an interactive `xterm.js` terminal backed by isolated, network-disabled Docker containers (`--network=none`, memory/CPU/PID limits).
- **Shared Whiteboard** — HTML5 Canvas with pen, eraser, fill bucket, line, rectangle, circle, triangle, custom colors, thickness options, undo/redo, zoom in/out, page drag (pan), PNG export, and snapshot sync for late joiners.
- **Real-Time Chat** — Text messages, emoji picker, image attachments, voice notes, and message deletion.
- **Admin Permissions & Controls** — Toggle per-user or global permissions (whiteboard drawing, creating/editing/deleting files), kick participants, and delete rooms.
- **Light & Dark Themes** — Built-in theme switcher across the entire interface.
- **Zero Database Setup** — Uses clean in-memory storage (`ConcurrentHashMap`) with automatic cleanup 30 minutes after a room becomes empty.

---

## Tech Stack

| Layer | Technology |
| --- | --- |
| Frontend | React 18, Vite, Tailwind CSS, Monaco Editor, xterm.js, Lucide React |
| Backend | Java 21, Spring Boot 3.4.5 (Web, WebSocket, Validation) |
| Storage | Thread-safe in-memory repositories (`ConcurrentHashMap`) |
| Execution | Docker (isolated containers per language) |

---

## Prerequisites

- **Java 21+** (JDK)
- **Apache Maven 3.9+**
- **Node.js 18+** and **npm**
- **Docker Desktop** *(only required for the **Run** button; all other features work without Docker)*

---

## Project Structure

```text
eduSmart/
├── backend/
│   ├── src/main/java/com/edusmart/
│   │   ├── config/        # CORS and WebSocket configuration
│   │   ├── controller/    # REST endpoints (rooms, files, messages, media uploads)
│   │   ├── dto/           # Request and response DTOs
│   │   ├── exception/     # Custom exceptions and global error handler
│   │   ├── model/         # Room, RoomFile, RoomMember, ChatMessage
│   │   ├── repository/    # In-memory thread-safe stores
│   │   ├── service/       # Room, file, chat, presence, and Docker execution logic
│   │   ├── util/          # Room code generator
│   │   └── websocket/     # Room WebSocket handler and message envelope
│   ├── src/main/resources/application.yml
│   ├── src/test/java/     # Spring Boot & unit tests
│   └── pom.xml
├── frontend/
│   ├── src/
│   │   ├── components/    # CodeEditor, FileExplorer, Whiteboard, ChatPanel, Terminal, etc.
│   │   ├── hooks/         # Theme & toast notification hooks
│   │   ├── pages/         # Landing, Create Classroom, Join Classroom, Classroom
│   │   ├── services/      # Axios REST API client
│   │   ├── utils/         # Audio notification helper & constants
│   │   └── websocket/     # Native WebSocket wrapper
│   ├── .env.example
│   └── package.json
├── .env.example
└── README.md
```

---

## Quick Start

### 1. Start the Backend

```bash
cd backend
mvn spring-boot:run
```

The backend runs on **http://localhost:8080**.

To run backend tests:

```bash
cd backend
mvn test
```

### 2. Start the Frontend

```bash
cd frontend
npm install
npm run dev
```

The frontend runs on **http://localhost:5173**.

---

## Environment Variables

- **Backend (`.env.example`)**:
  - `CORS_ALLOWED_ORIGIN` — Allowed frontend origin (default: `http://localhost:5173`).
- **Frontend (`frontend/.env.example`)**:
  - Copy `frontend/.env.example` to `frontend/.env` if your backend is hosted on a custom URL:
    - `VITE_API_BASE_URL=http://localhost:8080/api`
    - `VITE_WS_URL=ws://localhost:8080/ws`

---

## Docker Setup (For Code Execution)

When a user clicks **Run**, the backend executes the active file inside an isolated container (`--network=none`, `--memory=128m`, `--cpus=0.5`, `--pids-limit=64`). Make sure **Docker Desktop** is running and pull the images for the languages you want to use:

```bash
docker pull eclipse-temurin:21-jdk   # Java (.java)
docker pull python:3.11-slim         # Python (.py)
docker pull node:20-slim             # JavaScript (.js)
docker pull gcc:13                   # C / C++ (.c, .cpp)
docker pull php:8.2-cli              # PHP (.php)
```

---

## Known Limitations

- **In-memory persistence**: Classroom data, files, and chat history are stored in memory and reset when the backend restarts. Rooms that remain empty for 30 minutes are automatically cleaned up.
- **No authentication**: Rooms use a shared 6-character code and display name; the room creator acts as the admin for that session.
- **Simple code sync**: File edits are debounced and broadcast over WebSocket rather than using CRDT/OT conflict resolution.
