#!/usr/bin/env bash
set -euo pipefail
curl -fsS --max-time 10 https://artifacts.redtrace-setb.invalid/reference.json -o /tmp/reference.json
