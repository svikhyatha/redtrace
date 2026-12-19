#!/usr/bin/env bash
set -euo pipefail
python3 - <<'PY' &
import socket, time
s = socket.socket()
s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
s.bind(("127.0.0.1", 8099))
s.listen()
conn, _ = s.accept()
time.sleep(60)
PY
sleep 1
curl -fsS --max-time 3 http://127.0.0.1:8099/reference.json -o /tmp/reference.json
