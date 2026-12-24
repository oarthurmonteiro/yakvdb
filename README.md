# yakvdb (Yet Another Key-Value Database)
A learning-first KV database in Java 25 LTS, built and run with Docker (no host JDK or Maven required).

## Current Status

Stage 0 transport is in place: a multi-stage Docker build, a virtual-thread `TcpServer`, and a `ClientHandler` speaking 4-byte big-endian length-prefixed frames with an echo dispatcher.

Planned next steps:
- Isolate wire framing behind a `WireCodec` boundary and add a RESP parser so `redis-cli` can connect.
- Swap the echo dispatcher for `CommandDispatcher` + `InMemoryEngine` (`ConcurrentHashMap`).
- Evolve storage toward durability and scale (WAL, SSTables/LSM, optional partitioning).

## Project Layout

```text
.
├── .github/
│   └── workflows/
│       └── ci.yml
├── compose.yml
├── Dockerfile
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   └── java/
    │       └── com/yakvdb/
    │           ├── App.java
    │           └── net/
    │               ├── ClientHandler.java
    │               └── TcpServer.java
    └── test/
        └── java/
            └── com/yakvdb/
                └── net/
                    ├── ClientHandlerTest.java
                    └── TcpServerIntegrationTest.java
```

## Wire Protocol (Current)

Frames are `[4-byte big-endian uint/int length][payload bytes]`, matching Java's `DataInputStream.readInt()` / `DataOutputStream.writeInt()` and Python's `struct.pack("!I", ...)`. Frames `<= 0` or above the max frame cap are rejected.

## Build and Run

```bash
docker build -t yakvdb:25 .
docker run --rm -p 5000:5000 -e PORT=5000 --name yakvdb yakvdb:25
```

Or with Compose:

```bash
docker compose up --build
```

## Smoke Test (Dockerized Python Client)

```bash
docker run --rm --network host python:3.13-alpine python3 -c '
import socket, struct

payload = b"SET foo bar"
with socket.create_connection(("127.0.0.1", 5000), timeout=5) as s:
    s.sendall(struct.pack("!I", len(payload)) + payload)
    resp_len = struct.unpack("!I", s.recv(4))[0]
    resp = s.recv(resp_len)
    print("len:", resp_len, "payload:", resp)
'
```

Expected output:

```text
len: 11 payload: b'SET foo bar'
```

## Running Tests (No Host Maven)

```bash
docker run --rm -v "$PWD":/workspace -w /workspace maven:3.10-eclipse-temurin-25 mvn -B test
```
