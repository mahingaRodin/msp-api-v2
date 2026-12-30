#!/usr/bin/env bash
set -euo pipefail
set +x
cd "$(dirname "$0")"
umask 077
set -C
[[ ! -e .env ]] || exit 0
{
  printf 'MSP_DEMO_DB_PASSWORD=%s\nMSP_DEMO_JWT_SECRET=%s\nDEMO_ID=%s\n' "$(openssl rand -hex 24)" "$(openssl rand -hex 48)" "$(openssl rand -hex 6)"
  for i in 1 2 3 4; do printf 'LOGIN_%s=%s\n' "$i" "$(openssl rand -hex 20)"; done
} > .env
