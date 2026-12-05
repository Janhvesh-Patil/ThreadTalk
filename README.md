# ThreadTalk

A multi-client chat room built from scratch in Java — no frameworks, using raw `ServerSocket` networking and the SQLite JDBC driver. Multiple browser tabs connect over HTTP, with the frontend polling for messages every 2 seconds. Messages persist in SQLite across server restarts.

Built as a deliberate learning exercise to understand concurrency and backend fundamentals before Spring Boot.

---

## What it does

- Multiple browser clients connect simultaneously over HTTP
- Each client request is handled by a fixed thread pool of 7 worker threads
- Messages are stored in a thread-safe in-memory list and persisted to SQLite
- The frontend polls for new messages every 2 seconds
- Chat history survives server restarts
- Request validation with proper HTTP errors: malformed requests get `400`, oversized bodies (over 64 KB) get `413`, database failures get `500`
- Usernames are limited to 40 characters and messages to 2000; multi-line messages are supported
- Automatically creates the database directory on startup

---

## What it teaches

This project exists to make concurrency tangible before a framework hides it.

| Concept | Where it appears |
|---|---|
| Thread pool | `Server.java` — `ExecutorService` handles incoming client connections |
| Race conditions | `MessageStore` — shared mutable state accessed by multiple threads |
| `synchronized` | `MessageStore` and `Database` — protects shared state and database operations |
| JDBC with SQLite | Single shared connection, synchronized database operations, schema initialization on startup |
| Raw HTTP parsing | Manual request line, header, and body parsing (byte-accurate `Content-Length`) without a web framework |
| HTTP request handling | Routing, form parsing, validation, and HTTP response construction |

Spring Boot's request handling, transaction management, and connection pooling build on many of the same backend concepts explored in this project.

---

## Tech stack

- **Java** — built with Java 25, requires Java 21 or newer. Uses raw `ServerSocket`, `ExecutorService`, `synchronized`
- **SQLite via JDBC** — `org.xerial:sqlite-jdbc:3.53.2.0`
- **HTML / CSS / JavaScript** — vanilla, no frontend framework
- **Tailwind CSS** — via CDN for styling only

---

## Project structure

```text
ThreadTalk/
├── src/threadtalk/
│   ├── Server.java          # ServerSocket accept loop, thread pool, startup
│   ├── ClientHandler.java   # Parses HTTP, routes requests, writes responses
│   ├── MessageStore.java    # Thread-safe in-memory message list
│   ├── Database.java        # JDBC/SQLite — schema, insert, select
│   ├── HttpUtils.java       # Raw HTTP parser and response builder
│   └── Message.java         # Immutable message POJO
├── frontend/
│   ├── index.html
│   ├── style.css
│   └── script.js
├── test/
│   └── load_test.py         # Concurrent load test (Python 3, standard library only)
├── lib/                     # Created in step 2 (SQLite JDBC jar, not committed)
├── out/                     # Created in step 3 (compiled classes, not committed)
├── data/
│   └── chat.db              # Created automatically at runtime
└── README.md
```

---

## How to run

**Requirements:** Java 21+ and a terminal.

Run all commands from the **project root directory**.

### 1. Clone the repository

```bash
git clone https://github.com/Janhvesh-Patil/ThreadTalk.git
cd ThreadTalk
```

### 2. Download the SQLite JDBC driver

The project requires the SQLite JDBC driver. Download it into the `lib/` directory.

**Windows (PowerShell):**

```powershell
New-Item -ItemType Directory -Force lib
curl.exe -L -o lib/sqlite-jdbc-3.53.2.0.jar https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.53.2.0/sqlite-jdbc-3.53.2.0.jar
```

**macOS / Linux:**

```bash
mkdir -p lib
curl -L -o lib/sqlite-jdbc-3.53.2.0.jar https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.53.2.0/sqlite-jdbc-3.53.2.0.jar
```

### 3. Compile the project

**Windows (PowerShell):**

```powershell
New-Item -ItemType Directory -Force out
$files = Get-ChildItem -Path src/threadtalk -Filter *.java | ForEach-Object { $_.FullName }

javac -cp "lib/sqlite-jdbc-3.53.2.0.jar" -d out $files
```

**macOS / Linux:**

```bash
mkdir -p out
javac -cp "lib/sqlite-jdbc-3.53.2.0.jar" -d out src/threadtalk/*.java
```

### 4. Start the server

**Windows (PowerShell):**

```powershell
java -cp "out;lib/sqlite-jdbc-3.53.2.0.jar" threadtalk.Server
```

**macOS / Linux:**

```bash
java -cp "out:lib/sqlite-jdbc-3.53.2.0.jar" threadtalk.Server
```

The server starts on port `8081`. The `data/` directory and SQLite database are created automatically if they do not exist.

### 5. Open the application

Navigate to [http://localhost:8081](http://localhost:8081) in your browser. Open multiple tabs to test concurrent messaging.

---

## Testing

`test/load_test.py` sends 100 simultaneous `POST /send` requests, including non-ASCII text, quotes, `&`, `=` and `%`. It then checks that:

- all 100 requests returned `200`
- exactly 100 new messages were stored
- message IDs are unique and in increasing order

It needs Python 3 and nothing else. Start the server first, then run from the project root:

```bash
python test/load_test.py
```

Use `python3` on macOS / Linux. The test writes to the real database, so to reset the chat afterwards, stop the server and delete `data/chat.db`.

To check persistence manually: send a few messages, stop and restart the server, then reload the page. The same messages should appear in the same order.

---

## Concurrency design

`MessageStore` is the shared in-memory component accessed by client-handler threads. Its synchronized methods protect the message list from concurrent modifications and ensure that every thread sees the latest state.

When a message is added, `MessageStore` first persists it through `Database`. SQLite generates the message ID, which is returned and stored alongside the message in memory. If the database write fails, nothing is added to memory and the client receives a `500`, so a message never appears sent unless it was saved.

Saving to SQLite and adding to the in-memory list happen under one lock, so two concurrent requests cannot be saved in one order and listed in another: list order always matches database order. The cost is that reads wait while a write is in progress, which is acceptable at this scale.

`Database` uses a shared JDBC connection. Synchronized database operations prevent multiple Java threads from using that connection concurrently. Locks are always taken in the same order (`MessageStore`, then `Database`), and `Database` never calls back into `MessageStore`, so the two cannot deadlock.

At startup, existing messages are loaded from SQLite into `MessageStore`, allowing chat history to survive server restarts.

---

## Known limitations

- **Polling, not WebSockets** — the frontend checks for messages every 2 seconds rather than receiving push updates
- **Full history on every poll** — each polling request retrieves and sends the entire message history instead of only new messages
- **Single chat room** — no named rooms or user authentication
- **Needs internet for styling** — Tailwind CSS is loaded from a CDN, so the page is unstyled offline
- **Manual dependency management** — the SQLite JDBC driver must be downloaded manually; no build tool dependency management
- **Not production-ready** — basic HTTP implementation without the security, scalability, and operational features expected of a production server

These are intentional. The goal was to understand the underlying primitives, not to build a production system.