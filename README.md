# Gym CRM - API REST

API REST del Gym CRM (`com.gymcrm`): alta y gestion de Trainees y Trainers y de sus trainings.
Continua sobre el modulo de Hibernate (misma app, misma base y mismos services) y agrega la capa
web: `@RestController`, autenticacion, validacion, manejo de errores, logging por request y
documentacion Swagger. El modulo de Spring Boot suma Actuator (health indicators y metricas
Prometheus propias) y perfiles por entorno (`local`, `dev`, `stg`, `prod`), cada uno con su base.

- **Stack:** Java 21, Spring Boot 3.4.1 (Web, Data JPA, AOP, Validation, Actuator), Hibernate,
  H2 en memoria (local) y PostgreSQL (dev/stg/prod), Micrometer + Prometheus, springdoc-openapi
  2.7.0, JUnit 5 + Mockito + MockMvc, JaCoCo.
- **Enunciado cubierto:** los 17 endpoints y las 19 notas de `Task_Rest`, y los 3 puntos y 3 notas
  de `Task_Spring_Boot` (ver [Perfiles y entornos](#perfiles-y-entornos) y
  [Actuator: health y metricas](#actuator-health-y-metricas)).

## Como ejecutarla

Requisitos: JDK 21 y Maven 3.6.3 o superior (no hay Maven Wrapper).

```bash
mvn spring-boot:run
```

o generando el jar ejecutable:

```bash
mvn clean package
java -jar target/gym-crm-1.0-SNAPSHOT.jar
```

| Que | URL |
|---|---|
| API | http://localhost:8080/api |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| OpenAPI (JSON) | http://localhost:8080/v3/api-docs |
| Health | http://localhost:8080/actuator/health |
| Info | http://localhost:8080/actuator/info |
| Metricas (Prometheus) | http://localhost:8080/actuator/prometheus |

Sin elegir perfil arranca en **`local`**: base H2 **en memoria**, que se recrea en cada arranque
(`create-drop`) y se siembra desde `src/main/resources/import.sql`. Para los otros entornos ver
[Perfiles y entornos](#perfiles-y-entornos). Los datos de demo:

| Rol | Username | Password | Detalle |
|---|---|---|---|
| Trainee | `John.Doe` | `aB3dE9fG1h` | entrena con Mike.Smith |
| Trainee | `Alice.Wong` | `xT7pQ2mN8s` | entrena con Sara.Connor |
| Trainee | `Mark.Lopez` | `qW9eR2tY6u` | entrena con Mike.Smith |
| Trainer | `Mike.Smith` | `kL9wE2rT5y` | especialidad FITNESS |
| Trainer | `Sara.Connor` | `pO4iU7yH2j` | especialidad YOGA |

Tipos de entrenamiento (catalogo constante, Nota 14): `FITNESS`, `YOGA`, `ZUMBA`, `STRETCHING`,
`RESISTANCE`, `CARDIO`.

La demo de consola de los modulos anteriores (`ConsoleRunner`) esta **apagada por defecto**; para
verla: `java -jar target/gym-crm-1.0-SNAPSHOT.jar --gymcrm.console-demo=true`.

## Perfiles y entornos

Cada entorno es un perfil de Spring con su propio `application-{perfil}.properties`; lo comun queda
en `application.properties`. Lo que cambia entre entornos es sobre todo la base de datos (Nota 2):

| | `local` (por defecto) | `dev` | `stg` | `prod` |
|---|---|---|---|---|
| Base | H2 en memoria `gymcrm` | PostgreSQL `gymcrm_dev` | PostgreSQL `gymcrm_stg` | PostgreSQL `gymcrm_prod` |
| Host / usuario | embebida, `sa` | `DB_HOST` / `DB_USERNAME`, por defecto `localhost` / `gymcrm_dev` | `DB_HOST` / `DB_USERNAME` **obligatorios** | `DB_HOST` / `DB_USERNAME` **obligatorios** |
| Password | vacio | `DB_PASSWORD` (obligatorio) | `DB_PASSWORD` (obligatorio) | `DB_PASSWORD` (obligatorio) |
| Pool (Hikari) | default | 5 | 10 | 20, timeout 10 s |
| Esquema | Hibernate `create-drop` | Hibernate `create-drop` | `validate` + `db/postgresql/schema.sql` | `validate` + `db/postgresql/schema.sql` |
| Datos al arrancar | demo (`import.sql`) | demo (`import.sql`) | solo el catalogo (`db/postgresql/data.sql`) | solo el catalogo (`db/postgresql/data.sql`) |
| Log de `com.gymcrm` | DEBUG | DEBUG | INFO | INFO |
| Endpoints Actuator | health, info, metrics, prometheus | igual | igual | health, info, prometheus |
| Detalle del health | completo | completo | completo | solo el estado de cada componente |
| Umbral de latencia de la base | 500 ms | 300 ms | 250 ms | 200 ms |

- **Credenciales:** ningun password esta en el repo. `dev`, `stg` y `prod` lo leen de `DB_PASSWORD`;
  `stg` y `prod` tampoco tienen host ni usuario por defecto, para no conectarse por error a otra
  base. Si falta alguna variable, `DataSourceSettingsValidator` corta el arranque antes de crear el
  DataSource y nombra lo que falta (`Configuracion de base de datos incompleta para el perfil [prod]
  ... Could not resolve placeholder 'DB_PASSWORD'`). Sin ese chequeo Spring Boot dejaria el
  placeholder como texto literal e intentaria conectarse igual, con el host `${DB_HOST}` o el
  password `${DB_PASSWORD}`.
- **Esquema en stg/prod:** los datos sobreviven a los reinicios. Hibernate no toca el esquema y solo
  valida que coincida con las `@Entity`; lo crean los scripts idempotentes de `db/postgresql/`, que
  Spring ejecuta en cada arranque (`spring.sql.init`). `PostgresSchemaScriptsIntegrationTest` corre
  esos mismos scripts con `validate` en cada build, asi que si una entidad y el script dejan de
  coincidir, el build falla.
- **Log de arranque:** la ultima linea confirma entorno y base (la URL sin parametros, que podrian
  llevar credenciales):
  `Gym CRM listo | entorno=dev | perfiles=[dev] | base de datos=jdbc:postgresql://localhost:5432/gymcrm_dev`.

Para probar `dev`, `stg` y `prod` en una sola maquina con PostgreSQL, primero se crean las tres bases
y sus usuarios (una vez, como superusuario):

```bash
psql -U postgres -v dev_password=... -v stg_password=... -v prod_password=... -f scripts/postgresql/create-databases.sql
```

Despues se elige el perfil al arrancar (en PowerShell: `$env:DB_PASSWORD="..."`, etc.):

```bash
DB_PASSWORD=... java -jar target/gym-crm-1.0-SNAPSHOT.jar --spring.profiles.active=dev
```

```bash
DB_HOST=localhost DB_USERNAME=gymcrm_prod DB_PASSWORD=... java -jar target/gym-crm-1.0-SNAPSHOT.jar --spring.profiles.active=prod
```

## Actuator: health y metricas

### Health indicators propios (`/actuator/health`)

Se suman a los de Boot (`db`, `diskSpace`, `ping`):

| Componente | Que verifica | Estados |
|---|---|---|
| `databaseLatency` | Cuanto tarda la base en entregar y validar una conexion, contra un umbral por entorno (`gymcrm.health.database.max-latency`). Boot ya informa si la base responde; este indicador mide ademas cuanto tarda. | `UP` dentro del umbral · `DEGRADED` (estado propio) por encima: la app sigue atendiendo y responde HTTP 200 · `DOWN` si no valida o falla la conexion: HTTP 503 |
| `trainingTypeCatalog` | Que el catalogo constante `training_types` este sembrado: sin tipos no se puede registrar un trainer ni agendar un training, aunque la base este arriba. | `UP` con la cantidad de tipos · `DOWN` si esta vacio o la consulta falla |

```json
{"status":"UP","components":{
  "databaseLatency":{"status":"UP","details":{"latencyMs":1,"thresholdMs":500}},
  "trainingTypeCatalog":{"status":"UP","details":{"trainingTypes":6}}, "db":{...}, ...}}
```

El orden de severidad es `down, out-of-service, degraded, up, unknown`
(`management.endpoint.health.status.order`): un componente `DOWN` gana a uno `DEGRADED` en el
estado general.

### Metricas propias (`/actuator/prometheus`)

| Prometheus | Tipo | Que mide | Como se registra |
|---|---|---|---|
| `gymcrm_registrations_total{type="trainee"\|"trainer", result}` | counter | Altas de perfiles | `@Counted` en `createTraineeProfile` / `createTrainerProfile` |
| `gymcrm_logins_total{result="success"\|"failure"}` | counter | Intentos de login. Un body invalido (400) no cuenta. | `@Counted` en `AuthController.login` |
| `gymcrm_trainings_creation_seconds_{count,sum,max}` | timer | Cantidad y duracion de las altas de training | `@Timed` en `TrainingServiceImpl.createTraining` |
| `gymcrm_users_active{role="trainee"\|"trainer"}` | gauge | Usuarios activos por rol, leidos de la base en cada scrape | `ActiveUsersMetrics` (`MeterBinder`) |

- Todas llevan las etiquetas `application="gym-crm"` y `environment="<perfil>"`.
- Los nombres estan centralizados en `MetricNames`. Los contadores y el timer aparecen a partir de su
  primer evento; el gauge, desde el arranque.
- Los contadores y el timer usan anotaciones: los aspectos de Micrometer (`CountedAspect`, `TimedAspect`,
  activados con `management.observations.annotations.enabled=true`) los registran sin tocar la logica
  de los services, igual que los aspectos de logging del modulo AOP.

Para verlas en Prometheus, con la app corriendo en el puerto 8080:

```bash
prometheus --config.file=monitoring/prometheus.yml
```

y en http://localhost:9090 consultar, por ejemplo, `gymcrm_users_active` o
`rate(gymcrm_logins_total{result="failure"}[5m])`.

## Autenticacion (Nota 3)

| Endpoints | Como se autentica |
|---|---|
| Alta: `POST /api/trainees`, `POST /api/trainers` | No requiere. |
| Login y cambio de password (3 y 4) | Con los datos del request, en el **body**: `POST /api/auth/login` con `{username, password}` y `PUT /api/auth/password` con `{username, oldPassword, newPassword}`. |
| Todo el resto | Cabecera `Authorization: Basic base64(username:password)` (con curl: `-u username:password`). |

- Credenciales ausentes o invalidas: **401**.
- Cada usuario opera solo sobre su propio perfil: otro username en el path da **403**.
- `POST /api/trainings` lo puede agendar el trainee **o** el trainer de ese training; cualquier
  otro usuario, aun autenticado, recibe **403**.
- El enunciado original describia el login como `GET` con username/password como query params; se
  cambio a `POST` con el body tras el review del mentor: los query params quedan en access logs,
  proxies y el historial del navegador, algo que HTTPS no evita (protege el viaje de la request, no
  lo que tu propia infraestructura registra). HTTPS sigue siendo obligatorio igual: la diferencia es
  que el password ya no forma parte de la URL.

## Endpoints

| # | Metodo y ruta | Auth | Exito | Errores |
|---|---|---|---|---|
| 1 | `POST /api/trainees` | no | 201 + `Location` | 400 |
| 2 | `POST /api/trainers` | no | 201 + `Location` | 400, 404 (especialidad desconocida) |
| 3 | `POST /api/auth/login` | body | 200 | 400, 401 |
| 4 | `PUT /api/auth/password` | body | 200 | 400, 401 |
| 5 | `GET /api/trainees/{username}` | Basic | 200 | 401, 403, 404 |
| 6 | `PUT /api/trainees/{username}` | Basic | 200 | 400, 401, 403, 404 |
| 7 | `DELETE /api/trainees/{username}` | Basic | 200 | 401, 403, 404 |
| 8 | `GET /api/trainers/{username}` | Basic | 200 | 401, 403, 404 |
| 9 | `PUT /api/trainers/{username}` | Basic | 200 | 400, 401, 403, 404 |
| 10 | `GET /api/trainees/{username}/unassigned-trainers` | Basic | 200 | 401, 403 |
| 11 | `PUT /api/trainees/{username}/trainers` | Basic | 200 | 400, 401, 403, 404 |
| 12 | `GET /api/trainees/{username}/trainings?periodFrom&periodTo&trainerName&trainingType` | Basic | 200 | 400, 401, 403 |
| 13 | `GET /api/trainers/{username}/trainings?periodFrom&periodTo&traineeName` | Basic | 200 | 400, 401, 403 |
| 14 | `POST /api/trainings` | Basic | 200 | 400, 401, 403, 404 |
| 15 | `PATCH /api/trainees/{username}/status` | Basic | 200 | 400, 401, 403, 404, 409 |
| 16 | `PATCH /api/trainers/{username}/status` | Basic | 200 | 400, 401, 403, 404, 409 |
| 17 | `GET /api/training-types` | Basic | 200 | 401 |

- Campos requeridos/opcionales y nombres de request/response: los del PDF (los esquemas completos
  estan en Swagger UI). Fechas `yyyy-MM-dd`, duracion numerica (minutos), `isActive` booleano.
- En 6, 9 y 11 el username del **path** identifica el perfil; un `username` en el body se ignora
  (el username no se puede cambiar, Nota 7).
- Las respuestas 200 sin cuerpo son las que el PDF define como "200 OK".

## Ejemplos (curl)

```bash
# Con un usuario sembrado: perfil propio (Basic)
curl -u John.Doe:aB3dE9fG1h http://localhost:8080/api/trainees/John.Doe
# {"firstName":"John","lastName":"Doe","dateOfBirth":"1995-05-10","address":"123 Main St","isActive":true,
#  "trainersList":[{"trainerUsername":"Mike.Smith","trainerFirstName":"Mike","trainerLastName":"Smith","trainerSpecialization":"FITNESS"}]}

# Alta (sin auth): devuelve el username y el password generados
curl -X POST http://localhost:8080/api/trainees -H 'Content-Type: application/json' \
  -d '{"firstName":"Ana","lastName":"Garcia","dateOfBirth":"1999-05-01","address":"Calle 1"}'
# {"username":"Ana.Garcia","password":"<10 caracteres>"}

# Login y cambio de password: credenciales siempre en el body, nunca en la URL
curl -X POST http://localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"Ana.Garcia","password":"<password>"}'
curl -X PUT http://localhost:8080/api/auth/password -H 'Content-Type: application/json' \
  -d '{"username":"Ana.Garcia","oldPassword":"<password>","newPassword":"NuevaClave123"}'

# Activar/desactivar: la segunda vez con el mismo valor da 409 (no idempotente)
curl -u Ana.Garcia:NuevaClave123 -X PATCH http://localhost:8080/api/trainees/Ana.Garcia/status \
  -H 'Content-Type: application/json' -d '{"isActive":false}'
```

## Errores

Todos los errores son `application/problem+json` (RFC 9457) e incluyen el `transactionId` de la
request, para ubicar sus lineas en el log:

```json
{"type":"about:blank","title":"Conflict","status":409,"detail":"El usuario ya esta inactivo",
 "instance":"/api/trainees/Ana.Garcia/status","transactionId":"571d2532-676a-48ca-9690-03671fae7a28"}
```

| Status | Cuando |
|---|---|
| 400 | Falta un campo obligatorio, formato invalido (fecha, JSON mal formado, tipo) o validacion de negocio. El body trae `errors` con el detalle por campo. |
| 401 | Credenciales ausentes, mal formadas o incorrectas. |
| 403 | El usuario autenticado no puede operar sobre ese perfil / ese training. |
| 404 | El recurso referenciado no existe (perfil, trainer, trainee, especialidad). |
| 405 / 415 | Metodo HTTP o `Content-Type` no soportado. |
| 409 | Activar/desactivar un perfil que ya esta en ese estado. |
| 500 | Error inesperado: mensaje generico al cliente; el detalle queda solo en el log del servidor. |

## Idempotencia y semantica HTTP

| Metodo | Endpoints | Semantica |
|---|---|---|
| GET | 5, 8, 10, 12, 13, 17 | Seguro e idempotente. |
| PUT | 4, 6, 9, 11 | Idempotente: repetir la misma request deja el mismo estado. En el 4 repetirla devuelve 401 (el password actual ya cambio), pero el estado no cambia. `PUT .../trainers` reemplaza la lista completa; `[]` desasigna a todos. |
| DELETE | 7 | **Hard delete** con borrado en cascada de los trainings (Nota 10). Un DELETE repetido devuelve **401**: al borrarse la cuenta sus credenciales dejan de valer y ya no autentica. Devolver 404 obligaria a mirar el path antes de autenticar y dejaria averiguar que usernames existen. El estado del servidor no cambia, asi que sigue siendo idempotente. |
| PATCH | 15, 16 | **No idempotente** por requisito (Nota 9): pedir el estado en el que ya esta devuelve 409. |
| POST | 1, 2, 3, 14 | No idempotente: crea un recurso (1, 2, 14) o valida una credencial (3, sin efecto sobre el estado pero no es un metodo seguro/idempotente por definicion). |

## Reglas de negocio

- **Credenciales generadas (Nota 1):** username `firstName.lastName`, con numero de serie si ya
  existe (`John.Smith`, `John.Smith1`); password aleatorio de 10 caracteres alfanumericos.
- **Trainee y trainer a la vez (Nota 2):** no se puede. Cada alta crea su propia cuenta y el
  namespace de usernames es compartido: el mismo nombre dado de alta como trainee y como trainer
  da dos cuentas distintas (`Sam.Roe`, `Sam.Roe1`) que no pueden operar sobre el rol del otro.
- **Add Training:** el tipo se toma de la especialidad del trainer, y el trainer queda asociado al
  trainee. Solo lo agendan el trainee o el trainer del training.
- **Update Trainer:** la especialidad es de solo lectura; lo que se envie se ignora.
- **Trainers no asignados (10):** solo trainers activos que el trainee todavia no tiene.
- **Activar/desactivar:** la regla vive en `User.changeActiveStatus`, compartida por Trainee y Trainer.

## Logging (Nota 17)

1. **Nivel transaccion:** `TransactionIdFilter` genera un `transactionId` (UUID) por request y lo
   pone en el MDC de SLF4J. El patron de logback lo imprime en **todas** las lineas
   (`[txId=...]`), incluidas las del `LoggingAspect` de los services. Tambien se devuelve en la
   cabecera `X-Transaction-Id` y en el body de los errores.
2. **Nivel llamada:** `RequestResponseLoggingFilter` escribe una linea INFO por request con
   endpoint (y query string), request, status y respuesta:

   ```
   INFO  RequestResponseLoggingFilter [txId=8a079eb3-...] - HTTP PUT /api/auth/password | request: {"username":"Ana.Garcia","oldPassword":"***","newPassword":"***"} | response status: 200 | response:
   INFO  RequestResponseLoggingFilter [txId=a3b32b85-...] - HTTP POST /api/auth/login | request: {"username":"Ana.Garcia","password":"***"} | response status: 200 | response:
   ```

Niveles: `DEBUG` detalle interno de los services, `INFO` una linea por request y eventos de negocio,
`WARN` requests rechazados, autenticaciones fallidas y health indicators en `DOWN`/`DEGRADED`,
`ERROR` errores inesperados (500) con stack trace. El nivel de `com.gymcrm` depende del perfil
(`DEBUG` en local/dev, `INFO` en stg/prod). Las rutas `/actuator/**` no pasan por el log por request:
Prometheus scrapea cada 15 s y cada respuesta es el texto completo de las metricas.

El eco SQL de Hibernate (`spring.jpa.show-sql`) esta **apagado**: encendido imprime las filas de
`import.sql` al arrancar (con los passwords de demo) y una linea por consulta de cada request. Para
depurar el SQL: `java -jar target/gym-crm-1.0-SNAPSHOT.jar --logging.level.org.hibernate.SQL=DEBUG`
(cada sentencia sale con su `txId`).

**Sin datos sensibles:** `password`, `oldPassword` y `newPassword` se enmascaran (`***`) en JSON y
en el query string (defensa extra: ningun endpoint pone hoy un password ahi, justamente por esto);
un cuerpo que no es JSON valido no se loguea; las cabeceras (incluida `Authorization`) nunca se
loguean; el `toString()` de `User`, `Credentials`, `LoginRequest` y `ChangePasswordRequest` oculta
el password; los mensajes de error de parseo no se vuelcan al log.

## Documentacion Swagger (Nota 19)

El enunciado pide anotaciones "Swagger 2". Swagger 2 (Springfox) no funciona con Spring Boot 3
(migracion `javax` a `jakarta` y `AntPathMatcher` eliminado en Spring 6), asi que se documenta con
**springdoc-openapi** y las anotaciones `io.swagger.v3.oas.annotations` (`@Tag`, `@Operation`,
`@ApiResponses`, `@Parameter`, `@Schema`). Cada endpoint declara solo los codigos que realmente
puede devolver; los protegidos con Basic se marcan con candado y el boton *Authorize* de Swagger UI.

## Tests y cobertura

```bash
mvn test
```

- **258 tests:** unitarios (Mockito), de slice de controllers (`@WebMvcTest` + `MockMvc`) y de
  integracion sobre el contexto real (`RestApiIntegrationTest`, `GymCrmIntegrationTest`,
  `ConsoleRunnerTest`).
- `RestApiIntegrationTest` recorre la API completa sin mocks: los 17 endpoints y las notas del PDF
  (cascade delete, autenticacion antes de resolver referencias, ausencia de passwords en los logs,
  Swagger con los 17 endpoints y sus codigos). Cada clase de integracion usa su propia base H2.
- **Cobertura JaCoCo:** 97,8% de lineas (el build exige un minimo de 80%). Reporte en
  `target/site/jacoco/index.html` despues de `mvn test`.
- Los tests son independientes: la suite pasa con orden aleatorio de metodos y de clases.

## Estructura

```
src/main/java/com/gymcrm
  controller/    RestControllers: Auth, Trainee, Trainer, Training, TrainingType
  dto/           requests/responses como records con Bean Validation
  mapper/        entidad -> DTO
  service/       logica de negocio (autentican primero; @Transactional)
  dao/           acceso a datos con EntityManager (JPQL parametrizado)
  domain/        entidades JPA
  exception/     excepciones de negocio y GlobalExceptionHandler (ProblemDetail)
  web/security/  BasicAuthArgumentResolver (@AuthPrincipal), SelfAccessGuard
  web/logging/   TransactionIdFilter, RequestResponseLoggingFilter, SensitiveDataRedactor
  actuator/health/   DatabaseLatencyHealthIndicator, TrainingTypeCatalogHealthIndicator
  actuator/metrics/  MetricNames, ActiveUsersMetrics (gauge)
  config/        OpenApiConfig, WebMvcConfig, StartupEnvironmentLogger, DataSourceSettingsValidator
  aspect/        LoggingAspect (modulo AOP)
  facade/, console/  demo de consola (opt-in)
src/main/resources
  application.properties              configuracion comun
  application-{local,dev,stg,prod}.properties   lo propio de cada entorno
  import.sql                          datos de demo (local y dev)
  db/postgresql/                      schema.sql + data.sql (stg y prod)
monitoring/prometheus.yml             scrape de /actuator/prometheus
scripts/postgresql/                   crea las bases dev/stg/prod en un PostgreSQL local
```

Ver tambien [docs/HIBERNATE.md](docs/HIBERNATE.md) para el esquema y la capa de persistencia.
