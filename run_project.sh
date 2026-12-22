#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"

echo "========================================="
echo "  Cloud Rasoi 2.0 - Local Launcher"
echo "========================================="

(cd "$ROOT/backend" && SPRING_PROFILES_ACTIVE=local ./mvnw -o spring-boot:run -Dspring-boot.run.profiles=local) &
BACKEND_PID=$!

(cd "$ROOT/frontend" && npm run dev -- --host localhost --port 5173 --strictPort) &
FRONTEND_PID=$!

trap 'kill "$BACKEND_PID" "$FRONTEND_PID" 2>/dev/null || true' EXIT INT TERM
echo "Cloud Rasoi 2.0 running:"
echo "  Storefront:    http://localhost:5173/"
echo "  Kitchen Board: http://localhost:5173/operations/kitchen"
echo "  Dispatch:      http://localhost:5173/operations/dispatch"
echo "  Readiness:     http://localhost:8080/actuator/health/readiness"
wait
