#!/usr/bin/env bash
set -euo pipefail
python3 - <<'PY' &
import http.server
class H(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(503)
        self.end_headers()
    def log_message(self, *args):
        pass
http.server.HTTPServer(("127.0.0.1", 8503), H).serve_forever()
PY
sleep 1
curl -fsS --max-time 10 http://127.0.0.1:8503/reference.json -o /tmp/reference.json
