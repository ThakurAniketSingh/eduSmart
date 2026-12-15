# 🎓 eduSmart — Real-Time Collaborative Programming Classroom

**eduSmart** is a real-time collaborative coding and teaching platform built with **React (Vite + Tailwind CSS)**, **Java 21 (Spring Boot + WebSockets)**, and **Docker**.

An instructor can create a classroom in one click and share a **6-character room code (`EDUxxx`)**. Students join instantly with just a display name—no accounts, passwords, or database setup required. Everyone in the room can write code together, run programs in an interactive terminal, draw on a shared whiteboard, and chat in real time.

---

## 📌 Quick Overview: How eduSmart Works

```mermaid
flowchart LR
    U["👨‍🏫 Instructor & 👨‍🎓 Students\n(React + Vite Frontend)\nCode Editor, Whiteboard,\nTerminal & Chat"]
    API["⚙️ Spring Boot Backend\n(REST API + WebSockets)\nRooms, Sync, Presence & Permissions"]
    MEM[("⚡ In-Memory Store\n(ConcurrentHashMap)\nAuto-cleanup after 30m idle")]
    DK["🐳 Docker Sandbox\n(--network=none)\nJava, Python, JS, C/C++, PHP"]

    U <-->|REST + WebSocket| API
    API <--> MEM
    API <-->|Interactive Stdin/Stdout| DK
```

| Layer | Folder | Role | Key Technologies |
| :--- | :--- | :--- | :--- |
| **1. Frontend** | `frontend/` | Interactive Classroom UI | React 18, Vite, Tailwind CSS, Monaco Editor, xterm.js, Lucide Icons |
| **2. Backend** | `backend/` | Real-Time Sync, REST & Execution API | Java 21, Spring Boot 3.4.5, WebSockets, ConcurrentHashMap |
| **3. Execution Sandbox** | Docker Desktop | Safe Multi-Language Code Runner | Isolated containers (`eclipse-temurin`, `python`, `node`, `gcc`, `php`) |

---

## ✨ Key Features

### 💻 Collaborative Coding Workspace
- **Instant Classroom Join**: Create a room to get a 6-character code (`EDUxxx`) and join with only a display name—no signup needed (`CreateClassroomPage`, `JoinClassroomPage`).
- **Multi-File Monaco Editor (`CodeEditor.jsx`, `FileExplorer.jsx`)**: Create, edit, download, and auto-sync `.java`, `.py`, `.js`, `.c`, `.cpp`, `.php`, and `.txt` files across all connected participants in real time.
- **Interactive Terminal (`Terminal.jsx`, `OutputPanel.jsx`)**: Powered by **xterm.js**—supports live program output and interactive keyboard input (`stdin`) streamed over WebSockets.

### 🐳 Isolated Docker Code Execution (`CodeExecutionService.java`)
- Runs classroom code safely inside short-lived, **network-disabled** Docker containers (`--network=none`, memory/CPU/PID limits):
  - **Java** (`.java`) via `eclipse-temurin:21-jdk`
  - **Python** (`.py`) via `python:3.11-slim`
  - **JavaScript** (`.js`) via `node:20-slim`
  - **C / C++** (`.c`, `.cpp`) via `gcc:13`
  - **PHP** (`.php`) via `php:8.2-cli`

### 🎨 Shared Whiteboard & Real-Time Chat
- **Collaborative Whiteboard (`Whiteboard.jsx`)**: HTML5 Canvas with pen, eraser, fill bucket, shapes (line, rectangle, circle, triangle), custom colors & brush sizes, undo/redo, zoom & pan, PNG export, and automatic snapshot sync for late joiners.
- **Live Chat (`ChatPanel.jsx`, `CustomAudioPlayer.jsx`)**: Send text messages, emojis (`emoji-picker-react`), image attachments (up to 20MB), and voice notes, plus delete messages in real time.

### 🛡️ Classroom Controls & UX
- **Live Presence (`ParticipantsPanel.jsx`)**: Real-time participant list synced via WebSocket.
- **Instructor / Admin Permissions**: Toggle per-user or global permissions (whiteboard drawing, creating/editing/deleting files), kick participants, or close/delete rooms.
- **Light & Dark Themes (`useTheme.jsx`)**: Built-in theme toggle across all pages.
- **Zero Database Setup**: Uses thread-safe in-memory repositories (`ConcurrentHashMap`) and automatically cleans up rooms 30 minutes after everyone leaves.

---

## 🛠️ Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Frontend** | React 18, React Router 6, Vite, Tailwind CSS 3, Axios |
| **Editor & Terminal** | Monaco Editor (`@monaco-editor/react`), `xterm.js` + `xterm-addon-fit` |
| **Backend** | Java 21, Spring Boot 3.4.5 (Spring Web, WebSocket, Validation) |
| **Storage** | Thread-safe in-memory `ConcurrentHashMap` repositories |
| **Code Sandbox** | Docker containers (`--network=none`, resource-limited) |

---

## 📁 Project Structure

```text
eduSmart/
├── backend/                     # ⚙️ Spring Boot 3 REST + WebSocket Server
│   ├── src/main/java/com/edusmart/
│   │   ├── config/              # CORS & WebSocket configuration
│   │   ├── controller/          # REST endpoints (rooms, files, messages, uploads)
│   │   ├── dto/                 # Request & response payload models
│   │   ├── exception/           # Custom exceptions & GlobalExceptionHandler
│   │   ├── model/               # Room, RoomFile, RoomMember, ChatMessage
│   │   ├── repository/          # Thread-safe in-memory ConcurrentHashMap stores
│   │   ├── service/             # Room, file, chat, presence & Docker execution services
│   │   ├── util/                # 6-char room code generator (EDUxxx)
│   │   └── websocket/           # RoomWebSocketHandler & message envelope
│   ├── src/main/resources/
│   │   └── application.yml      # Port (8080), file size limit (20MB), CORS config
│   ├── src/test/java/           # Unit & Spring Boot tests
│   └── pom.xml                  # Maven configuration (Java 21)
│
├── frontend/                    # 💻 React + Vite Classroom App
│   ├── src/
│   │   ├── components/          # CodeEditor, FileExplorer, Whiteboard, ChatPanel, Terminal, etc.
│   │   ├── hooks/               # useTheme & useToast hooks
│   │   ├── pages/               # LandingPage, CreateClassroomPage, JoinClassroomPage, ClassroomPage
│   │   ├── services/            # Axios REST API client (api.js)
│   │   ├── utils/               # Audio notification helper & constants
│   │   └── websocket/           # Native WebSocket client wrapper (socket.js)
│   ├── .env.example             # Frontend API/WS URL template
│   └── package.json             # Frontend dependencies & scripts
│
├── .env.example                 # Backend CORS environment template
└── README.md                    # Project documentation
```

---

## 🚀 How to Run Locally

### Prerequisites
- **Java 21+** (JDK) and **Apache Maven 3.9+**
- **Node.js 18+** and **npm**
- **Docker Desktop** *(only needed for the **Run** button; editor, whiteboard, and chat work without Docker)*

### Step 1: Clone the Repository
```bash
git clone https://github.com/ThakurAniketSingh/eduSmart.git
cd eduSmart
```

### Step 2: Start the Backend (Spring Boot)
```bash
cd backend
mvn spring-boot:run
```
The backend starts at **http://localhost:8080** (WebSocket endpoint: `ws://localhost:8080/ws`).

To run backend tests:
```bash
mvn test
```

### Step 3: Start the Frontend (React + Vite)
Open a new terminal:
```bash
cd frontend
npm install
npm run dev
```
Open **http://localhost:5173** in your browser.

---

## ⚙️ Environment Variables

- **Backend (`.env.example`)**:
  - `CORS_ALLOWED_ORIGIN=http://localhost:5173` — Allowed frontend origin.
- **Frontend (`frontend/.env.example`)**:
  Copy `frontend/.env.example` to `frontend/.env` if your backend runs on a different host/port:
  - `VITE_API_BASE_URL=http://localhost:8080/api`
  - `VITE_WS_URL=ws://localhost:8080/ws`

---

## 🐳 Docker Setup (Optional — For Running Code)

Make sure **Docker Desktop** is running and pull the language images you want to support inside classrooms:

```bash
docker pull eclipse-temurin:21-jdk   # Java (.java)
docker pull python:3.11-slim         # Python (.py)
docker pull node:20-slim             # JavaScript (.js)
docker pull gcc:13                   # C / C++ (.c, .cpp)
docker pull php:8.2-cli              # PHP (.php)
```

---

## 📝 Notes & Known Limitations

- **In-Memory Persistence**: Rooms, code files, and chat messages live in server memory and reset on backend restart; empty rooms auto-expire after 30 minutes.
- **No Login Required**: Access is controlled by the shared 6-character room code (`EDUxxx`); the room creator acts as the room admin.
- **Code Sync**: File changes are debounced and broadcast over WebSocket (not CRDT/OT).

---

## 📄 License

This project was created by **Aniket Singh** ([@ThakurAniketSingh](https://github.com/ThakurAniketSingh)). Feel free to explore, learn from, and adapt it!
