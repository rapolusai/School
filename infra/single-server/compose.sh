#!/bin/sh
# docker compose for the production stack, with .env (settings and secrets) and release.env (APP_TAG, the image tag
# that runs; written by deploy.sh). Use it for everything: ./compose.sh ps | logs -f api | exec db psql -U postgres
set -eu
cd "$(dirname "$0")"
if [ ! -f .env ]; then
    echo "No .env here: run ./generate-secrets.sh and fill in the REQUIRED values first." >&2
    exit 1
fi
[ -f release.env ] || echo "APP_TAG=latest" > release.env
# SHARED_PROXY=1 in .env: Akshara sits behind the server's existing proxy (docker-compose.shared.yml).
files="-f docker-compose.prod.yml"
if grep -qx 'SHARED_PROXY=1' .env; then
    files="$files -f docker-compose.shared.yml"
    if grep -q '^SHARED_PROXY_NETWORK=.' .env; then
        files="$files -f docker-compose.shared-network.yml"
    fi
fi
# shellcheck disable=SC2086
exec docker compose $files --env-file .env --env-file release.env "$@"
