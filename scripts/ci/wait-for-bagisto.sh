#!/usr/bin/env bash
# Polls the storefront homepage until it responds (or times out), so CI
# doesn't start running tests against a container that's still mid-boot
# (first-run migrations, cache warmup). A fixed `sleep N` either wastes
# time on a fast boot or isn't enough on a slow one -- this adapts to
# whichever actually happens.
set -euo pipefail

URL="${1:-http://localhost:8080}"
TIMEOUT_SECONDS="${2:-180}"

echo "Waiting for $URL to respond (timeout ${TIMEOUT_SECONDS}s)..."

elapsed=0
until curl --silent --fail --output /dev/null "$URL"; do
  if [ "$elapsed" -ge "$TIMEOUT_SECONDS" ]; then
    echo "Timed out after ${TIMEOUT_SECONDS}s waiting for $URL"
    exit 1
  fi

  sleep 5
  elapsed=$((elapsed + 5))
  echo "  ...still waiting (${elapsed}s elapsed)"
done

echo "$URL is up."
