#!/usr/bin/env bash
set -euo pipefail
curl -fsS --max-time 10 http://127.0.0.1:9/reference.json -o /tmp/reference.json
