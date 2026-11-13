# syntax=docker/dockerfile:1

# ==================================================================================================
# Imagen de gym-crm (el microservicio PRINCIPAL / "Main").
#
# El contexto de build es la RAIZ del repo (el proyecto es un monorepo Maven: gym-crm hereda del pom
# padre y depende de test-support), asi que se construye desde ahi:
#
#   docker build -f gym-crm/Dockerfile -t gym-crm:1.0 .
#
# Como viene, la imagen corre SOLA (integraciones apagadas): H2 en memoria y sin broker ni Eureka.
# Para encender las integraciones no se reconstruye nada: se pisan las variables de entorno al correrla
# (ver docker-compose.yml y docs/DOCKER.md).
# ==================================================================================================

# --------------------------------------------------------------------------------------------------
# Etapa 1: COMPILAR. Usa un JDK + Maven completos, que pesan mucho y NO viajan a la imagen final.
# --------------------------------------------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# Todo el repo (menos lo que excluye .dockerignore): el pom padre lista todos los modulos y Maven los
# necesita presentes aunque aca solo se compile uno.
COPY . .

# -pl gym-crm -am : compila gym-crm y los modulos de los que depende (-am = also make).
# -Dmaven.test.skip=true : los tests corren en el pipeline (`mvn verify`), no al armar la imagen.
# --mount=type=cache : guarda ~/.m2 entre builds, asi las librerias se bajan una sola vez.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -q -pl gym-crm -am package -Dmaven.test.skip=true -Djacoco.skip=true \
    && cp gym-crm/target/gym-crm-*.jar /workspace/app.jar

# --------------------------------------------------------------------------------------------------
# Etapa 2: EJECUTAR. Solo un JRE 21 y el jar: sin Maven, sin codigo fuente, sin compilador.
# --------------------------------------------------------------------------------------------------
FROM eclipse-temurin:21-jre AS runtime

# Usuario sin privilegios: si alguien vulnera la app, no es root dentro del contenedor.
RUN groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app --home-dir /app --shell /usr/sbin/nologin app \
    && mkdir -p /app/config /app/logs \
    && chown -R app:app /app
WORKDIR /app

COPY --from=build --chown=app:app /workspace/app.jar /app/app.jar
# Logs a consola Y a /app/logs/gym-crm.log (ver el comentario de ese archivo).
COPY --chown=app:app docker/logback-container.xml /app/config/logback.xml

USER app

# --- Valores por defecto = integraciones APAGADAS (Subtarea 1) --------------------------------------
# local            : perfil con H2 en memoria, no necesita base de datos.
# EUREKA_..=false  : no busca el discovery-server (la mensajeria reemplazo a las llamadas HTTP entre servicios).
# ..WORKLOAD_ENABLED=false : no publica avisos en ActiveMQ, asi que no necesita broker ni sus credenciales.
ENV SPRING_PROFILES_ACTIVE=local \
    EUREKA_CLIENT_ENABLED=false \
    GYMCRM_INTEGRATION_WORKLOAD_ENABLED=false \
    APP_LOG_FILE=/app/logs/gym-crm.log \
    LOGGING_CONFIG=file:/app/config/logback.xml \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0"

# Puerto DENTRO del contenedor (server.port). Hacia afuera se publica con `-p <host>:8080`.
EXPOSE 8080

# Docker marca el contenedor "healthy" cuando el Actuator responde 200 (DEGRADED tambien da 200).
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
    CMD curl -fsS http://localhost:8080/actuator/health || exit 1

# `exec` hace que java sea el proceso 1: recibe SIGTERM de `docker stop` y cierra Spring ordenadamente.
# Forma con `sh -c` para que $JAVA_OPTS se pueda cambiar al correr (-e JAVA_OPTS=...).
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
