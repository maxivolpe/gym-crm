# syntax=docker/dockerfile:1

# ==================================================================================================
# Imagen de trainer-workload-service (el microservicio de REPORTE / "Report").
#
# El contexto de build es la RAIZ del repo (monorepo Maven: el servicio hereda del pom padre):
#
#   docker build -f trainer-workload-service/Dockerfile -t trainer-workload-service:1.0 .
#
# Como viene, la imagen corre SOLA (integraciones apagadas): no consume la cola de ActiveMQ ni se conecta
# a MongoDB. Para encenderlas se pisan variables de entorno al correrla (docker-compose.yml, docs/DOCKER.md).
# ==================================================================================================

# --------------------------------------------------------------------------------------------------
# Etapa 1: COMPILAR (JDK + Maven; no viajan a la imagen final).
# --------------------------------------------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY . .

# -pl trainer-workload-service -am : este servicio y los modulos de los que depende.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -q -pl trainer-workload-service -am package -Dmaven.test.skip=true -Djacoco.skip=true \
    && cp trainer-workload-service/target/trainer-workload-service-*.jar /workspace/app.jar

# --------------------------------------------------------------------------------------------------
# Etapa 2: EJECUTAR (solo JRE 21 + el jar).
# --------------------------------------------------------------------------------------------------
FROM eclipse-temurin:21-jre AS runtime

RUN groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app --home-dir /app --shell /usr/sbin/nologin app \
    && mkdir -p /app/config /app/logs \
    && chown -R app:app /app
WORKDIR /app

COPY --from=build --chown=app:app /workspace/app.jar /app/app.jar
COPY --chown=app:app docker/logback-container.xml /app/config/logback.xml

USER app

# --- Valores por defecto = integraciones APAGADAS (Subtarea 1) --------------------------------------
# GYMCRM_WORKLOAD_MESSAGING_ENABLED=false    : no consume la cola (no necesita broker ni BROKER_PASSWORD).
# GYMCRM_WORKLOAD_MONGO_ENSURE_INDEXES=false : no crea los indices al arrancar (eso exige una Mongo viva).
# MANAGEMENT_HEALTH_MONGO_ENABLED=false      : el health no hace ping a Mongo, que no esta.
# EUREKA_CLIENT_ENABLED=false                : no busca el discovery-server.
# Lo que NO se puede apagar ni se hornea en la imagen: SERVICE_JWT_SECRET (el secreto de los tokens de
# servicio). Es obligatorio y se pasa al correr (-e SERVICE_JWT_SECRET=...): un secreto dentro de una
# imagen queda a la vista de cualquiera que la tenga.
ENV SPRING_PROFILES_ACTIVE=local \
    EUREKA_CLIENT_ENABLED=false \
    GYMCRM_WORKLOAD_MESSAGING_ENABLED=false \
    GYMCRM_WORKLOAD_MONGO_ENSURE_INDEXES=false \
    MANAGEMENT_HEALTH_MONGO_ENABLED=false \
    APP_LOG_FILE=/app/logs/trainer-workload-service.log \
    LOGGING_CONFIG=file:/app/config/logback.xml \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0"

EXPOSE 8081

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
    CMD curl -fsS http://localhost:8081/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
