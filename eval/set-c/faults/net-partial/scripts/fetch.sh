#!/usr/bin/env bash
set -euo pipefail
python3 - <<'PY' &
import socket
s = socket.socket()
s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
s.bind(("127.0.0.1", 8102))
s.listen()
conn, _ = s.accept()
conn.recv(4096)
conn.sendall(b"HTTP/1.1 200 OK\r\nContent-Length: 5000\r\n\r\n" + b"x" * 100)
conn.close()
PY
sleep 1
curl -fsS --max-time 10 http://127.0.0.1:8102/reference.json -o /tmp/reference.json
