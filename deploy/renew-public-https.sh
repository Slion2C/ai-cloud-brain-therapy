#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"
compose=(docker compose -f docker-compose.yml -f docker-compose.https.yml)
"${compose[@]}" run --rm --no-deps certbot renew --quiet
"${compose[@]}" exec -T admin-web nginx -t
"${compose[@]}" exec -T admin-web nginx -s reload
