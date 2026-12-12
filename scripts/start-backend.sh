#!/usr/bin/env bash
set -euo pipefail

# Inicia el backend completo de Minimarket ERP en modo híbrido:
# 1) Levanta PostgreSQL 16 en Docker (crea las 4 BDs independientes si no existen)
# 2) Compila e inicia los 6 microservicios Spring Boot en orden de dependencia
# 3) Espera a que cada servicio responda UP en /actuator/health

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOG_DIR="$ROOT_DIR/logs"
PID_FILE="$LOG_DIR/backend.pids"
mkdir -p "$LOG_DIR"

# Cargar variables de .env si existe, o usar valores por defecto
if [[ -f "$ROOT_DIR/.env" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "$ROOT_DIR/.env"
  set +a
fi

export DB_USERNAME="${DB_USERNAME:-minimarket}"
export DB_PASSWORD="${DB_PASSWORD:-minimarket123}"
export JWT_SECRET="${JWT_SECRET:-minimarket-pos-secret-de-256-bits-para-jwt-firma-hmac-sha256}"

echo "==> 1. Iniciando PostgreSQL 16 (Docker)..."
(cd "$ROOT_DIR" && docker compose up -d postgres)

echo "==> Esperando a PostgreSQL en localhost:5432..."
for i in $(seq 1 30); do
  if docker exec minimarket-postgres pg_isready -U "$DB_USERNAME" -d postgres >/dev/null 2>&1; then
    echo "    PostgreSQL listo."
    break
  fi
  sleep 1
  if [[ "$i" -eq 30 ]]; then
    echo "ERROR: PostgreSQL no respondió a tiempo." >&2
    exit 1
  fi
done

wait_health() {
  local name="$1"
  local port="$2"
  echo "==> Esperando $name en http://localhost:$port/actuator/health ..."
  for i in $(seq 1 90); do
    if curl -sf "http://localhost:$port/actuator/health" | grep -q '"UP"'; then
      echo "    $name UP (puerto $port)"
      return 0
    fi
    sleep 1
  done
  echo "ERROR: $name no levantó en puerto $port. Revisa $LOG_DIR/$name.log" >&2
  exit 1
}

start_service() {
  local name="$1"
  local port="$2"
  local db_name="${3:-}"

  echo "==> Compilando e iniciando $name (:$port)..."
  (
    cd "$ROOT_DIR/backend/$name"
    ./gradlew bootJar --no-daemon -x test >/dev/null
    local jar_file
    jar_file="$(ls build/libs/*.jar | grep -v 'plain' | head -n 1)"
    if [[ -n "$db_name" ]]; then
      SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/$db_name" \
      SPRING_DATASOURCE_USERNAME="$DB_USERNAME" \
      SPRING_DATASOURCE_PASSWORD="$DB_PASSWORD" \
      nohup java -jar "$jar_file" > "$LOG_DIR/$name.log" 2>&1 &
    else
      nohup java -jar "$jar_file" > "$LOG_DIR/$name.log" 2>&1 &
    fi
    echo "$!" >> "$PID_FILE"
  )
  wait_health "$name" "$port"
}

rm -f "$PID_FILE"

# Orden de arranque respetando dependencias
start_service "user-auth-service" 8081 "db_minimarket_users"
start_service "inventory-service" 8082 "db_minimarket_inventory"
start_service "dte-sii-service"   8084 "db_minimarket_dte"
start_service "sales-service"     8083 "db_minimarket_sales"
start_service "bff-service"       8085 ""
start_service "api-gateway"       8080 ""

echo ""
echo "=========================================================="
echo " Minimarket ERP Backend INICIADO correctamente"
echo " API Gateway: http://localhost:8080"
echo " Swagger UI:  http://localhost:8081..8085/swagger-ui.html"
echo " Logs:        $LOG_DIR/*.log"
echo " Detener:     ./scripts/stop-backend.sh"
echo "=========================================================="
