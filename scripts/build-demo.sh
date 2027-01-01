#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
fe=${MSP_FE:-../msp-fe}
[[ -f $fe/package-lock.json ]]
bash mvnw -B -DskipTests package
docker build --platform linux/amd64 -t msp-api:demo -f deploy/msp-demo/Dockerfile target
docker build --platform linux/amd64 -t msp-web:demo --target web --build-arg VITE_REGISTER_DEMO=true "$fe"
docker build --platform linux/amd64 -t msp-proxy:demo --target proxy "$fe"
