# syntax=docker/dockerfile:1

# ==================================================================================================
# Imagen del message-broker (ActiveMQ Classic embebido en Spring Boot): la COLA que une a gym-crm con
# trainer-workload-service. No es uno de los dos microservicios de la tarea, pero sin ella no hay
# integracion por cola que probar (Subtarea 2).
#
#   docker build -f message-broker/Dockerfile -t gym-message-broker:1.0 .
#
# Necesita BROKER_PASSWORD al correr (obligatorio, el mismo que usan los dos servicios).
# ==================================================================================================

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY . .

RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -q -pl message-broker -am package -Dmaven.test.skip=true -Djacoco.skip=true \
    && cp message-broker/target/message-broker-*.jar /workspace/app.jar

FROM eclipse-temurin:21-jre AS runtime

# /data es donde ActiveMQ guarda los mensajes en disco (KahaDB). Se crea y se entrega al usuario ANTES de
# declararlo VOLUME: un volumen nuevo copia el duenio de la carpeta de la imagen, y si fuera root el broker
# (que no es root) no podria escribir.
RUN groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app --home-dir /app --shell /usr/sbin/nologin app \
    && mkdir -p /app/logs /data \
    && chown -R app:app /app /data
WORKDIR /app

COPY --from=build --chown=app:app /workspace/app.jar /app/app.jar

USER app

# BROKER_BIND_HOST=0.0.0.0 : por defecto el broker escucha solo en localhost, que dentro de un contenedor
#                            significa "solo yo mismo"; hay que abrirlo para que los otros contenedores entren.
# BROKER_DATA_DIR=/data    : carpeta de los mensajes persistentes (volumen).
# LOGGING_FILE_NAME        : Spring Boot escribe el log tambien en ese archivo, ademas de la consola.
ENV BROKER_BIND_HOST=0.0.0.0 \
    BROKER_DATA_DIR=/data \
    LOGGING_FILE_NAME=/app/logs/message-broker.log \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0"

VOLUME /data

# 61616: puerto OpenWire de ActiveMQ. No es HTTP, asi que no hay /actuator: el health es "el puerto acepta conexiones".
EXPOSE 61616

HEALTHCHECK --interval=10s --timeout=5s --start-period=40s --retries=5 \
    CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/61616' || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
