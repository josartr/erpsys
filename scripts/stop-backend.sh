#!/usr/bin/env bash
set -euo pipefail

# Detiene los microservicios iniciados con ./scripts/start-backend.sh
# Pasa --with-db para detener también el contenedor de PostgreSQL.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PID_FILE="$ROOT_DIR/logs/backend.pids"

if [[ -f "$PID_FILE" ]]; then
  echo "==> Deteniendo microservicios del backend..."
  while read -r pid; do
    if [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null; then
      kill "$pid" 2>/dev/null || true
    fi
  done < "$PID_FILE"
  rm -f "$PID_FILE"
  echo "    Microservicios detenidos."
else
  echo "No se encontró $PID_FILE (no hay microservicios iniciados por start-backend.sh)."
fi

if [[ "${1:-}" == "--with-db" ]]; then
  echo "==> Deteniendo PostgreSQL (Docker)..."
  (cd "$ROOT_DIR" && docker compose stop postgres)
fi
