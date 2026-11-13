#!/usr/bin/env bash
# Subtarea 2 SIN docker compose: lo mismo que hace docker-compose.yml, comando por comando, para ver que pasa por dentro.
#
#   bash docker/manual.sh up      crea la red gym-net, los volumenes y levanta los 5 contenedores
#   bash docker/manual.sh down    borra los contenedores, la red y los volumenes
#
# Lee los secretos del archivo .env de la raiz (copiar .env.example). Las imagenes gym-crm:1.0,
# trainer-workload-service:1.0 y gym-message-broker:1.0 tienen que estar construidas (docs/DOCKER.md, Subtarea 1).
set -euo pipefail
cd "$(dirname "$0")/.."

NETWORK=gym-net
CONTAINERS=(trainer-workload-service gym-crm gym-message-broker gym-mongo gym-postgres)
VOLUMES=(postgres-data mongo-data broker-data)

if [ "${1:-}" = "down" ]; then
  docker rm -f "${CONTAINERS[@]}" 2>/dev/null || true
  docker network rm "$NETWORK" 2>/dev/null || true
  docker volume rm "${VOLUMES[@]}" 2>/dev/null || true
  echo "Todo borrado."
  exit 0
fi
[ "${1:-}" = "up" ] || { echo "Uso: bash docker/manual.sh up|down"; exit 1; }

set -a; . ./.env; set +a
: "${DB_PASSWORD:?}" "${BROKER_PASSWORD:?}" "${JWT_SECRET:?}" "${SERVICE_JWT_SECRET:?}"

# Espera a que un contenedor este "healthy" (lo que en compose hace `depends_on: condition: service_healthy`).
wait_healthy() {
  for _ in $(seq 1 90); do
    [ "$(docker inspect -f '{{.State.Health.Status}}' "$1")" = healthy ] && return 0
    sleep 2
  done
  echo "$1 no llego a healthy" >&2; exit 1
}

# 1) LA RED. Una red "bridge" definida por el usuario trae un DNS interno: los contenedores conectados a ella se
#    encuentran por su NOMBRE. En la red bridge por defecto de Docker eso NO existe.
docker network create "$NETWORK"

# 2) Los datos. Un volumen nombrado sobrevive a que el contenedor se borre.
for v in "${VOLUMES[@]}"; do docker volume create "$v" >/dev/null; done

# 3) La base relacional, la de documentos y la cola. `--network` los conecta a gym-net; NO llevan `-p`, asi que
#    quedan alcanzables solo desde dentro de la red.
docker run -d --name gym-postgres --network "$NETWORK" \
  -e POSTGRES_DB=gymcrm_dev -e POSTGRES_USER=gymcrm_dev -e POSTGRES_PASSWORD="$DB_PASSWORD" \
  -v postgres-data:/var/lib/postgresql/data \
  --health-cmd 'pg_isready -U gymcrm_dev -d gymcrm_dev' --health-interval 5s --health-retries 10 \
  postgres:17-alpine

docker run -d --name gym-mongo --network "$NETWORK" \
  -v mongo-data:/data/db \
  --health-cmd "mongosh --quiet --eval \"quit(db.adminCommand('ping').ok === 1 ? 0 : 1)\"" --health-interval 5s --health-retries 10 \
  mongo:8.0

docker run -d --name gym-message-broker --network "$NETWORK" \
  -e BROKER_PASSWORD="$BROKER_PASSWORD" -v broker-data:/data \
  gym-message-broker:1.0

wait_healthy gym-postgres; wait_healthy gym-mongo; wait_healthy gym-message-broker

# 4) Los dos microservicios. Aca SI hay `-p host:contenedor`: son lo unico que se publica hacia afuera. Los hosts de
#    las URLs son los NOMBRES de los contenedores de arriba (gym-postgres, gym-mongo, gym-message-broker).
docker run -d --name gym-crm --network "$NETWORK" -p "${GYM_CRM_PORT:-8090}:8080" \
  -e SPRING_PROFILES_ACTIVE=dev \
  -e DB_HOST=gym-postgres -e DB_NAME=gymcrm_dev -e DB_USERNAME=gymcrm_dev -e DB_PASSWORD="$DB_PASSWORD" \
  -e JWT_SECRET="$JWT_SECRET" \
  -e GYMCRM_INTEGRATION_WORKLOAD_ENABLED=true \
  -e BROKER_URL=tcp://gym-message-broker:61616 -e BROKER_PASSWORD="$BROKER_PASSWORD" \
  gym-crm:1.0

docker run -d --name trainer-workload-service --network "$NETWORK" -p "${WORKLOAD_PORT:-8091}:8081" \
  -e SPRING_PROFILES_ACTIVE=dev \
  -e GYMCRM_WORKLOAD_MESSAGING_ENABLED=true -e GYMCRM_WORKLOAD_MONGO_ENSURE_INDEXES=true \
  -e MANAGEMENT_HEALTH_MONGO_ENABLED=true \
  -e MONGODB_URI=mongodb://gym-mongo:27017/gymcrm_workload_dev \
  -e BROKER_URL=tcp://gym-message-broker:61616 -e BROKER_PASSWORD="$BROKER_PASSWORD" \
  -e SERVICE_JWT_SECRET="$SERVICE_JWT_SECRET" \
  trainer-workload-service:1.0

wait_healthy gym-crm; wait_healthy trainer-workload-service
docker ps --format 'table {{.Names}}\t{{.Status}}\t{{.Ports}}' --filter network="$NETWORK"
