#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../deploy/msp-demo"
bash init.sh
if [[ -n $(docker compose ps -q db) ]]; then bash db.sh backup; fi
docker compose up -d --wait --wait-timeout 180
for url in /login /pos/shift /branch/shifts; do
  curl -fsS "http://127.0.0.1:8080$url" | grep -i '<html' >/dev/null
done
node acceptance.mjs --inspect
