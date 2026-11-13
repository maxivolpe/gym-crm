# Docker: la plataforma en contenedores (Task_Docker)

Como correr el microservicio **principal** (`gym-crm`, el "Main") y el de **reporte** (`trainer-workload-service`, el
"Report") en Docker: primero cada uno solo, con las integraciones apagadas; despues juntos, en una red propia y con la base de
datos y la cola encendidas; y por ultimo entrando a los contenedores a leer sus logs.

Todo lo de este documento se corrio de verdad antes de escribirlo (Docker 29.9.3 con Docker Desktop, Windows 11), salvo lo que
se aclara como no probado.

## Archivos

| Archivo | Para que |
|---|---|
| [`gym-crm/Dockerfile`](../gym-crm/Dockerfile) | Imagen del servicio principal (puerto 8080 dentro del contenedor) |
| [`trainer-workload-service/Dockerfile`](../trainer-workload-service/Dockerfile) | Imagen del servicio de reporte (puerto 8081) |
| [`message-broker/Dockerfile`](../message-broker/Dockerfile) | Imagen de la cola (ActiveMQ, puerto 61616). No es uno de los dos servicios de la tarea, pero sin ella no hay integracion por cola que probar |
| [`docker-compose.yml`](../docker-compose.yml) | Subtarea 2: los 5 contenedores (2 servicios + cola + PostgreSQL + MongoDB) en la red `gym-net` |
| [`.env.example`](../.env.example) | Plantilla de los secretos que lee compose (`cp .env.example .env`). El `.env` real no se versiona |
| [`docker/manual.sh`](../docker/manual.sh) | La Subtarea 2 SIN compose: `docker network create` + `docker run`, comando por comando |
| [`docker/logback-container.xml`](../docker/logback-container.xml) | Configuracion de logs que solo usan las imagenes (consola + archivo) |
| [`.dockerignore`](../.dockerignore) | Que NO entra al contexto de build (`target/`, `.git`, `.env`...) |

## Requisitos

- Docker Desktop **abierto**. Si `docker ps` dice `failed to connect to the docker API ... dockerDesktopLinuxEngine`, el motor
  no esta corriendo: abrir Docker Desktop y esperar a que diga "Engine running".
- Puertos libres del host: **8090** (gym-crm) y **8091** (trainer-workload-service). Dentro de Docker los servicios siguen en
  8080 y 8081; se publican en otros puertos porque 8080/8081 suelen estar ocupados en una maquina de desarrollo. Si 8090/8091
  tambien lo estan: `GYM_CRM_PORT` / `WORKLOAD_PORT` en el `.env` (compose) o en el entorno (`manual.sh`), o cambiar el `-p`.
- Todos los comandos se corren **desde la raiz del repo**. El proyecto es un monorepo Maven (los servicios heredan del POM
  padre), asi que el contexto de build es la raiz, no la carpeta del servicio.

---

## Subtarea 1: Dockerfiles, imagenes y ejecucion con las integraciones apagadas

### Como esta armado cada Dockerfile

Los tres tienen la misma forma, en **dos etapas** (multi-stage):

1. **`build`**: `maven:3.9-eclipse-temurin-21`. Copia el repo y compila solo ese modulo
   (`mvn -pl <modulo> -am package -Dmaven.test.skip=true`). El cache de `~/.m2` se guarda entre builds
   (`--mount=type=cache`), asi las librerias se bajan una sola vez. Los tests no corren aca: corren con `mvn verify`.
2. **`runtime`**: `eclipse-temurin:21-jre`. Solo el JRE y el jar: nada de Maven, codigo fuente ni compilador. La imagen de
   build (`maven:3.9-eclipse-temurin-21`, ~0,8 GB) se usa para compilar y se descarta: no viaja a la imagen final.

Ademas:

- **Usuario sin privilegios** (`app`, uid 10001): si alguien vulnerara la app, no seria root dentro del contenedor.
- **`HEALTHCHECK`**: `docker ps` muestra `(healthy)` cuando el Actuator responde 200 (el broker, que no habla HTTP, se verifica
  con "el puerto 61616 acepta conexiones").
- **`exec java ...`** como proceso 1: `docker stop` le llega al JVM como SIGTERM y Spring cierra ordenadamente (se midio: parar
  los 5 contenedores tarda ~3 s y en el log aparece `SpringApplicationShutdownHook ... Shutdown completed`; el codigo de
  salida 143 es el normal de una terminacion por SIGTERM).
- **Ningun secreto en la imagen.** Las imagenes solo traen valores "integraciones apagadas" (variables `ENV`); las
  contrasenas y claves se pasan al correr.

### Que significa "integraciones apagadas"

Las imagenes vienen **ya configuradas para correr solas**, con variables de entorno por defecto (relaxed binding de Spring Boot:
`GYMCRM_INTEGRATION_WORKLOAD_ENABLED` es la propiedad `gymcrm.integration.workload.enabled`):

| Servicio | Integracion | Apagada con | Resultado |
|---|---|---|---|
| gym-crm | Base de datos | perfil `local` | H2 en memoria, no necesita servidor |
| gym-crm | Cola | `GYMCRM_INTEGRATION_WORKLOAD_ENABLED=false` | no publica avisos ni pide `BROKER_PASSWORD` |
| gym-crm | Eureka | `EUREKA_CLIENT_ENABLED=false` | no busca el discovery-server |
| trainer-workload-service | Cola | `GYMCRM_WORKLOAD_MESSAGING_ENABLED=false` | no consume avisos ni pide `BROKER_PASSWORD` |
| trainer-workload-service | MongoDB | `GYMCRM_WORKLOAD_MONGO_ENSURE_INDEXES=false` y `MANAGEMENT_HEALTH_MONGO_ENABLED=false` | arranca sin Mongo (sin crear indices ni vigilarlo); las consultas de datos responden 503 |
| trainer-workload-service | Eureka | `EUREKA_CLIENT_ENABLED=false` | idem |

Para **encenderlas** no se reconstruye nada: se pisan estas variables al correr (Subtarea 2).

### Construir las imagenes

```bash
docker build -f gym-crm/Dockerfile                  -t gym-crm:1.0                  .
docker build -f trainer-workload-service/Dockerfile -t trainer-workload-service:1.0 .
docker build -f message-broker/Dockerfile           -t gym-message-broker:1.0       .
docker images
```

El primer build tarda ~3 min (baja las imagenes base y las librerias de Maven); los siguientes, menos, por el cache. Tamanios
medidos: `gym-crm` 634 MB, `trainer-workload-service` 579 MB, `gym-message-broker` 490 MB.

### Correrlas solas

```bash
docker run -d --name gym-crm-standalone -p 8090:8080 gym-crm:1.0

docker run -d --name workload-standalone -p 8091:8081 \
  -e SERVICE_JWT_SECRET="una-clave-de-prueba-de-al-menos-32-caracteres" \
  trainer-workload-service:1.0
```

`SERVICE_JWT_SECRET` es lo unico que el servicio de reporte exige siempre (el secreto de sus tokens de servicio, minimo 32
caracteres): por eso no esta horneado en la imagen. El de gym-crm no hace falta en `local`: genera una clave efimera.

Esperar ~1 minuto a `(healthy)` en `docker ps` (la JVM tarda en arrancar dentro de Docker Desktop) y probar:

```bash
curl http://localhost:8090/actuator/health        # {"status":"UP", ... "db":{"database":"H2"} ...}
curl http://localhost:8091/actuator/health        # {"status":"UP"}

# gym-crm funciona completo, con H2 y sin cola: dar de alta un trainee
curl -X POST http://localhost:8090/api/trainees -H 'Content-Type: application/json' \
  -d '{"firstName":"Ana","lastName":"Garcia","dateOfBirth":"1999-05-01","address":"Calle 1"}'

# Swagger UI de cada uno
#   http://localhost:8090/swagger-ui.html      http://localhost:8091/swagger-ui.html
```

Lo que se comprobo corriendo asi: alta de trainee y trainer, **alta de un training sin broker** (HTTP 200, no publica nada),
401 sin token, perfil con token, Swagger y Prometheus en gym-crm; y en el servicio de reporte, 401 sin token y **503 limpio**
(sin 500) al pedir datos con un token valido, porque Mongo esta apagado a proposito.

Para seguir con la Subtarea 2, borrarlos (liberan los puertos): `docker rm -f gym-crm-standalone workload-standalone`.

---

## Subtarea 2: red de Docker y ejecucion con la base de datos y la cola

### La red

Los 5 contenedores se conectan a **una red propia, `gym-net`** (tipo `bridge`). Lo importante es que una red definida por el
usuario trae un **DNS interno**: cada contenedor se encuentra por su nombre (`postgres`, `mongo`, `message-broker`...), no por
IP, y las IP pueden cambiar sin romper nada. En la red `bridge` por defecto de Docker eso no existe. Por eso las URLs de
configuracion dicen `jdbc:postgresql://postgres:5432/...`, `tcp://message-broker:61616` y `mongodb://mongo:27017/...`.

```
 host ──:8090──▶ gym-crm ──SQL──────────▶ postgres
 host ──:8091──▶ trainer-workload-service ──▶ mongo
                  gym-crm ──cola ActiveMQ──▶ message-broker ──▶ trainer-workload-service
                 └──────────────────  red gym-net  ──────────────────┘
```

Solo los dos servicios publican puerto al host (`-p`). **PostgreSQL, MongoDB y el broker no**: son alcanzables unicamente
desde dentro de `gym-net`. Es una decision de seguridad (no exponer una base al host) y evita choques con un PostgreSQL o un
MongoDB que ya esten instalados en la maquina. Para mirar una base se entra al contenedor (`docker exec`).

### Con docker compose (lo habitual)

```bash
cp .env.example .env          # y reemplazar cada CAMBIAR_ por un valor propio (openssl rand -hex 24 / -base64 48)
docker compose up -d --build
docker compose ps             # los 5 en (healthy), ~1,5 min la primera vez
```

Los secretos salen del `.env` (que esta en `.gitignore` y `.dockerignore`); si falta alguno, compose corta con un mensaje que
nombra la variable (`${VAR:?...}`).

### Sin compose (los mismos pasos a mano)

[`docker/manual.sh`](../docker/manual.sh) hace exactamente lo mismo con comandos `docker` sueltos, para ver que pasa por dentro.
Lo esencial:

```bash
docker network create gym-net
docker run -d --name gym-postgres --network gym-net -e POSTGRES_DB=gymcrm_dev -e POSTGRES_USER=gymcrm_dev \
  -e POSTGRES_PASSWORD="$DB_PASSWORD" -v postgres-data:/var/lib/postgresql/data postgres:17-alpine
docker run -d --name gym-mongo --network gym-net -v mongo-data:/data/db mongo:8.0
docker run -d --name gym-message-broker --network gym-net -e BROKER_PASSWORD="$BROKER_PASSWORD" \
  -v broker-data:/data gym-message-broker:1.0
docker run -d --name gym-crm --network gym-net -p 8090:8080 \
  -e SPRING_PROFILES_ACTIVE=dev -e DB_HOST=gym-postgres -e DB_PASSWORD="$DB_PASSWORD" -e JWT_SECRET="$JWT_SECRET" \
  -e GYMCRM_INTEGRATION_WORKLOAD_ENABLED=true \
  -e BROKER_URL=tcp://gym-message-broker:61616 -e BROKER_PASSWORD="$BROKER_PASSWORD" gym-crm:1.0
docker run -d --name trainer-workload-service --network gym-net -p 8091:8081 \
  -e SPRING_PROFILES_ACTIVE=dev -e GYMCRM_WORKLOAD_MESSAGING_ENABLED=true \
  -e GYMCRM_WORKLOAD_MONGO_ENSURE_INDEXES=true -e MANAGEMENT_HEALTH_MONGO_ENABLED=true \
  -e MONGODB_URI=mongodb://gym-mongo:27017/gymcrm_workload_dev \
  -e BROKER_URL=tcp://gym-message-broker:61616 -e BROKER_PASSWORD="$BROKER_PASSWORD" \
  -e SERVICE_JWT_SECRET="$SERVICE_JWT_SECRET" trainer-workload-service:1.0
```

`bash docker/manual.sh up` (y `down` para borrar todo) lee los secretos del `.env`, espera a que cada dependencia este
`healthy` antes de arrancar a quien la usa, y es la version verificada. Es **uno u otro**: compose y `manual.sh` usan los mismos
nombres de contenedor, no correrlos a la vez.

### Que cambia respecto de la Subtarea 1

Las variables que se pisan al correr (las del `docker-compose.yml`):

| Variable | gym-crm | trainer-workload-service |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev` (PostgreSQL en vez de H2) | `dev` |
| Base de datos | `DB_HOST`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | `MONGODB_URI`, `GYMCRM_WORKLOAD_MONGO_ENSURE_INDEXES=true`, `MANAGEMENT_HEALTH_MONGO_ENABLED=true` |
| Cola | `GYMCRM_INTEGRATION_WORKLOAD_ENABLED=true` | `GYMCRM_WORKLOAD_MESSAGING_ENABLED=true` |
| Broker | `BROKER_URL`, `BROKER_PASSWORD` | `BROKER_URL`, `BROKER_PASSWORD` |
| Secretos propios | `JWT_SECRET` | `SERVICE_JWT_SECRET` |

### Comprobar que las integraciones andan

`/actuator/health` de gym-crm pasa de `"database":"H2"` a **`"database":"PostgreSQL"`** y suma un componente **`jms: ActiveMQ`**.
Y el recorrido completo entre contenedores:

```bash
# 1. dar de alta un trainee (devuelve username, password y token) y un trainer
curl -X POST http://localhost:8090/api/trainees -H 'Content-Type: application/json' \
  -d '{"firstName":"Carla","lastName":"Mendez","dateOfBirth":"1998-03-02","address":"Av 2"}'
curl -X POST http://localhost:8090/api/trainers -H 'Content-Type: application/json' \
  -d '{"firstName":"Dario","lastName":"Rios","specialization":"FITNESS"}'

# 2. con el token del trainee, agregar un training de 45 min: gym-crm lo guarda en PostgreSQL y publica un aviso en la cola
curl -X POST http://localhost:8090/api/trainings -H 'Content-Type: application/json' -H "Authorization: Bearer $TOKEN" \
  -d '{"traineeUsername":"Carla.Mendez","trainerUsername":"Dario.Rios","trainingName":"Sesion","trainingDate":"2026-11-20","trainingDuration":45}'

# 3. el servicio de reporte retira el aviso de la cola y lo suma en MongoDB. Se consulta con un token de servicio
#    (scripts/service-token.sh, con el mismo SERVICE_JWT_SECRET del .env):
curl -H "Authorization: Bearer $SERVICE_TOKEN" http://localhost:8091/api/trainer-workloads/Dario.Rios
# {"trainerUsername":"Dario.Rios", ... "years":[{"year":2026,"months":[{"month":11,"trainingSummaryDuration":45}]}]}
```

Verificado: dos trainings de 45 y 30 min dieron `trainingSummaryDuration: 75`; las filas estaban en PostgreSQL
(`docker exec gym-postgres psql -U gymcrm_dev -d gymcrm_dev -c 'select count(*) from trainings'`), el documento y el indice
`idx_trainer_first_last_name` en MongoDB (`docker exec gym-mongo mongosh gymcrm_workload_dev --eval 'db.trainer_training_summaries.find()'`),
y `docker network inspect gym-net` listaba los 5 contenedores.

Apagar: `docker compose down` (conserva los datos en los volumenes) o `docker compose down -v` (los borra).

---

## Subtarea 3: una shell dentro de los contenedores y los logs de la aplicacion

```bash
docker exec -it gym-crm bash                    # prompt dentro del contenedor (tambien: sh)
docker exec -it trainer-workload-service bash
docker exec -it gym-message-broker bash
```

Adentro (el usuario es `app`, no root):

```bash
whoami; hostname                                 # app, <id del contenedor>
ps -eo pid,user,args                             # PID 1 = java -jar /app/app.jar
ls -la /app /app/logs                            # el jar, la config de logs y el archivo de log
tail -f /app/logs/gym-crm.log                    # el log en vivo (Ctrl+C para salir)
grep ' ERROR \| WARN ' /app/logs/gym-crm.log     # solo problemas
grep 'POST /api/trainings' /app/logs/gym-crm.log # una operacion concreta
getent hosts postgres message-broker mongo       # el DNS de gym-net en accion
env | grep -E 'SPRING|BROKER_URL|DB_HOST'        # la configuracion que recibio (los passwords tambien estan: cuidado al compartir pantalla)
exit
```

Los logs estan **en dos lugares**: lo que sale por la consola del contenedor, que lee `docker logs`, y un archivo dentro de el
(`/app/logs/gym-crm.log`, `/app/logs/trainer-workload-service.log`, `/app/logs/message-broker.log`), que se lee desde la shell. El
archivo lo escribe [`docker/logback-container.xml`](../docker/logback-container.xml), una configuracion que **solo existe en las
imagenes** (se activa con `LOGGING_CONFIG`): el `logback.xml` de cada servicio, el de fuera de Docker, no se toco. El archivo
rota por dia y por tamano (10 MB por archivo, 7 dias, tope total de 100 MB), asi no llena el disco del contenedor.

Sin entrar al contenedor:

```bash
docker logs -f gym-crm                 # seguir el log en vivo
docker logs --since 5m trainer-workload-service
docker compose logs -f                 # los de todos, mezclados y con el nombre del servicio
```

### Seguir una operacion entre dos contenedores

Cada linea lleva `[txId=...]`, el identificador de la transaccion. gym-crm lo manda dentro del aviso de la cola y el servicio de
reporte lo adopta, asi que **el mismo id aparece en los logs de los dos**. Se comprobo con un `POST /api/trainings`:

```bash
docker exec gym-crm sh -c "grep -m1 'POST /api/trainings' /app/logs/gym-crm.log"      # copiar el txId de la linea
docker exec gym-crm sh -c "grep '<txId>' /app/logs/gym-crm.log"
#   ... JmsTrainerWorkloadClient - Aviso publicado en la cola trainer-workload.updates: ADD de Dario.Rios (45 min ...)
docker exec trainer-workload-service sh -c "grep '<txId>' /app/logs/trainer-workload-service.log"
#   ... WorkloadMessageListener - Aviso recibido: ADD de Dario.Rios (45 min ...)
#   ... TrainerTrainingSummaryServiceImpl - Aviso procesado: resultado=APPLIED, trainer=Dario.Rios, accion=ADD, minutos=45 ...
```

En una corrida sana, lo unico en nivel WARN de ambos servicios es el aviso de arranque de Spring Cloud LoadBalancer sobre su
cache (`LoadBalancerCacheAutoConfiguration`), inofensivo y previo a esta tarea.

---

## Guion para mostrarselo al mentor (~5 min)

```bash
docker version                                   # el motor tiene que responder (Client y Server)
docker images | grep -E 'gym|workload'           # las 3 imagenes construidas desde los Dockerfiles

# Subtarea 1: cada servicio solo
docker run -d --name gym-crm-standalone -p 8090:8080 gym-crm:1.0
docker run -d --name workload-standalone -p 8091:8081 -e SERVICE_JWT_SECRET="una-clave-de-prueba-de-al-menos-32-caracteres" trainer-workload-service:1.0
docker ps                                        # esperar (healthy); abrir http://localhost:8090/swagger-ui.html
docker rm -f gym-crm-standalone workload-standalone

# Subtarea 2: red + base de datos + cola
docker compose up -d                             # (con el .env ya creado)
docker network inspect gym-net                   # los 5 contenedores en la misma red
curl http://localhost:8090/actuator/health       # database: PostgreSQL, jms: ActiveMQ
#   alta de trainee/trainer, alta de un training y consulta en el servicio de reporte (arriba)

# Subtarea 3: dentro de los contenedores
docker exec -it gym-crm bash                     # tail -f /app/logs/gym-crm.log, grep del txId, exit
docker exec -it trainer-workload-service bash    # el mismo txId en el otro servicio
docker logs --tail 20 gym-message-broker
```

## Decisiones, limitaciones y trampas

- **PowerShell vs Git Bash.** En **Git Bash para Windows**, un argumento que empieza con `/` se "traduce" a una ruta de Windows:
  `docker exec gym-crm grep x /app/logs/gym-crm.log` llega como `C:/Program Files/Git/app/logs/...` y falla. Solucion: poner el
  comando entero dentro de `sh -c "..."` (como en los ejemplos de arriba), o anteponer `MSYS_NO_PATHCONV=1`. En PowerShell no pasa.
- **El arranque tarda ~1 min.** Dentro de Docker Desktop (pocos CPU) la JVM + Spring tardan: se midio ~70 s para gym-crm cuando
  arrancan dos a la vez. El `HEALTHCHECK` tiene un `start-period` de 60 s para no marcarlos `unhealthy` por eso.
- **Los datos de gym-crm no sobreviven a reiniciar gym-crm.** El perfil `dev` usa `ddl-auto=create-drop` (decision de `Task_Spring_Boot`):
  recrea el esquema y la semilla en cada arranque. El volumen de PostgreSQL queda, pero las tablas se vuelven a crear. MongoDB
  y el broker si conservan sus datos, asi que despues de reiniciar solo gym-crm los totales de Mongo ya no corresponden a ninguna
  fila de PostgreSQL. Para un entorno real: perfil `stg`/`prod` (`ddl-auto=validate`, `DB_HOST` y `DB_USERNAME` obligatorios).
- **Los secretos viajan por variables de entorno**, que `docker inspect <contenedor>` muestra. Es el mecanismo que usan las
  propiedades de Spring de este proyecto (`${DB_PASSWORD}`...); para algo mas estricto (Docker secrets, un gestor de secretos) habria
  que adaptar la lectura. Nunca van en la imagen ni en el repo.
- **Sin TLS y MongoDB sin usuario.** Todo el trafico va por `gym-net` sin cifrar y MongoDB no tiene autenticacion: aceptable
  porque ninguna de las dos bases ni el broker se publican al host, no para un entorno compartido (alli: usuario y password en
  `MONGODB_URI` y TLS terminado por un proxy).
- **Eureka (`discovery-server`) no se dockeriza ni se usa.** Desde `Task_Messaging` ningun servicio se llama por HTTP, asi que
  las imagenes lo traen apagado. Si se quisiera, es una imagen mas con el mismo molde.
- **Una sola instancia de cada servicio.** El escalado horizontal del consumidor (varias instancias leyendo la misma cola) se
  probo fuera de Docker (`scripts/verify-platform.sh`); en contenedores no se probo.
