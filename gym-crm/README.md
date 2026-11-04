# Gym CRM - API REST

API REST del Gym CRM (`com.gymcrm`): alta y gestion de Trainees y Trainers y de sus trainings.
Continua sobre el modulo de Hibernate (misma app, misma base y mismos services) y agrega la capa
web: `@RestController`, validacion, manejo de errores, logging por request y documentacion Swagger.
El modulo de Spring Boot suma Actuator (health indicators y metricas Prometheus propias) y perfiles
por entorno (`local`, `dev`, `stg`, `prod`), cada uno con su base. El modulo de Spring Security suma
**autenticacion con JWT**, passwords con salt + hash (BCrypt), proteccion contra fuerza bruta,
logout y CORS.

- **Stack:** Java 21, Spring Boot 3.4.1 (Web, Data JPA, AOP, Validation, Actuator, Security),
  Hibernate, H2 en memoria (local) y PostgreSQL (dev/stg/prod), Micrometer + Prometheus,
  springdoc-openapi 2.7.0, jjwt 0.13.0, JUnit 5 + Mockito + MockMvc, JaCoCo.
- **Enunciado cubierto:** los 17 endpoints y las 19 notas de `Task_Rest`, los 3 puntos y 3 notas de
  `Task_Spring_Boot` (ver [Perfiles y entornos](#perfiles-y-entornos) y
  [Actuator: health y metricas](#actuator-health-y-metricas)) y los 7 puntos y 2 notas de
  `Task_Spring_Security` (ver [Seguridad](#seguridad-task_spring_security)).

## Como ejecutarla

> **Estructura multi-modulo:** este servicio vive en la carpeta `gym-crm/` de la plataforma (ver el
> [README de la raiz](../README.md)). Los comandos de este README se ejecutan **desde esta
> carpeta** (`gym-crm/`); desde la raiz se construye con `mvn -pl gym-crm -am verify`.
>
> **Integracion con `trainer-workload-service` (Task_Messaging):** al agregar un training o borrar un trainee, `gym-crm`
> publica un aviso en una cola de ActiveMQ y, si el **broker** no lo confirma, revierte la operacion (503/504/502). Ya no
> llama al microservicio por HTTP, asi que no depende de que este vivo. Por defecto la integracion esta **habilitada** y pide
> la variable `BROKER_PASSWORD` y un broker levantado (el modulo `message-broker`). Para correr `gym-crm` **solo**, como
> antes: `--gymcrm.integration.workload.enabled=false`. El detalle (modo estricto, compensacion, perfiles, limitaciones)
> esta en el [README de la raiz](../README.md).

Requisitos: JDK 21 y Maven 3.6.3 o superior (no hay Maven Wrapper). Estos comandos arrancan `gym-crm` **solo**; para
levantarlo junto al broker y al microservicio (modo completo, con `BROKER_PASSWORD`) ver el
[README de la raiz](../README.md#como-ejecutarlo).

```bash
mvn spring-boot:run -Dspring-boot.run.arguments="--gymcrm.integration.workload.enabled=false --eureka.client.enabled=false"
```

o generando el jar ejecutable:

```bash
mvn clean package -DskipTests
java -jar target/gym-crm-1.0-SNAPSHOT.jar --gymcrm.integration.workload.enabled=false --eureka.client.enabled=false
```

| Que | URL | Token |
|---|---|---|
| API | http://localhost:8080/api | si (salvo alta y login) |
| Swagger UI | http://localhost:8080/swagger-ui.html | no (las llamadas que hace desde ahi si lo piden: boton *Authorize*) |
| OpenAPI (JSON) | http://localhost:8080/v3/api-docs | no |
| Health | http://localhost:8080/actuator/health | no |
| Info | http://localhost:8080/actuator/info | no |
| Metricas (Prometheus) | http://localhost:8080/actuator/prometheus | no (lo scrapea Prometheus) |
| Resto de `/actuator` (p. ej. `metrics`) | http://localhost:8080/actuator/metrics | si |

Sin elegir perfil arranca en **`local`**: base H2 **en memoria**, que se recrea en cada arranque
(`create-drop`) y se siembra desde `src/main/resources/import.sql`. En local no hace falta ninguna
variable de entorno (la clave de firma de los tokens se genera sola, ver [Seguridad](#seguridad-task_spring_security)).
Para los otros entornos ver [Perfiles y entornos](#perfiles-y-entornos).

### Usuarios de demo

Se loguean con `POST /api/auth/login`. En la base sus passwords estan guardados **hasheados** (BCrypt),
igual que los de cualquier usuario creado por la API; estos son los que se escriben para entrar:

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
| Secreto de los JWT | efimero (se genera al arrancar) o `JWT_SECRET` | `JWT_SECRET` (obligatorio) | `JWT_SECRET` (obligatorio) | `JWT_SECRET` (obligatorio) |
| Origenes CORS | `localhost:3000`, `:4200`, `:5173` | `CORS_ALLOWED_ORIGINS`, por defecto los de local | `CORS_ALLOWED_ORIGINS`, por defecto **ninguno** | `CORS_ALLOWED_ORIGINS`, por defecto **ninguno** |
| Pool (Hikari) | default | 5 | 10 | 20, timeout 10 s |
| Esquema | Hibernate `create-drop` | Hibernate `create-drop` | `validate` + `db/postgresql/schema.sql` | `validate` + `db/postgresql/schema.sql` |
| Datos al arrancar | demo (`import.sql`) | demo (`import.sql`) | solo el catalogo (`db/postgresql/data.sql`) | solo el catalogo (`db/postgresql/data.sql`) |
| Log de `com.gymcrm` | DEBUG | DEBUG | INFO | INFO |
| Endpoints Actuator | health, info, metrics, prometheus | igual | igual | health, info, prometheus |
| Detalle del health | completo | completo | completo | solo el estado de cada componente |
| Umbral de latencia de la base | 500 ms | 300 ms | 250 ms | 200 ms |
| Broker de mensajeria (`BROKER_URL`) | `tcp://localhost:61616` | igual, por defecto | **obligatoria** | **obligatoria** |
| Timeout de envio al broker | 3 s | 5 s | 3 s | 2 s |

- **Credenciales:** ningun password ni secreto esta en el repo. `dev`, `stg` y `prod` leen
  `DB_PASSWORD` y `JWT_SECRET` del entorno; `stg` y `prod` tampoco tienen host ni usuario por
  defecto, para no conectarse por error a otra base. Si falta alguna variable,
  `RequiredSettingsValidator` corta el arranque antes de crear el DataSource y nombra lo que falta
  (`Configuracion incompleta para el perfil [prod] ... Could not resolve placeholder 'DB_PASSWORD'`).
  Sin ese chequeo Spring Boot dejaria el placeholder como texto literal e intentaria conectarse igual,
  con el host `${DB_HOST}`, el password `${DB_PASSWORD}` o, peor, **firmando los tokens con la clave
  literal `${JWT_SECRET}`**, un secreto publico.
- **Broker (Task_Messaging):** con la integracion habilitada, TODOS los perfiles exigen `BROKER_PASSWORD` (la misma que usa el
  `message-broker`), y `stg` y `prod` tambien `BROKER_URL`; `BROKER_USERNAME` es opcional (`gymcrm`). Con
  `gymcrm.integration.workload.enabled=false` no se pide nada del broker. Se validan igual que `DB_PASSWORD`: si faltan, el
  arranque se corta nombrando la variable.
- **Esquema en stg/prod:** los datos sobreviven a los reinicios. Hibernate no toca el esquema y solo
  valida que coincida con las `@Entity`; lo crean los scripts idempotentes de `db/postgresql/`, que
  Spring ejecuta en cada arranque (`spring.sql.init`). `PostgresSchemaScriptsIntegrationTest` corre
  esos mismos scripts con `validate` en cada build, asi que si una entidad y el script dejan de
  coincidir, el build falla. La columna `users.password` (255) alcanza de sobra para un hash BCrypt (60).
- **Log de arranque:** dos lineas confirman con que quedo corriendo (la URL sin parametros, que podrian
  llevar credenciales; y la politica de seguridad, nunca el secreto):
  `Gym CRM listo | entorno=dev | perfiles=[dev] | base de datos=jdbc:postgresql://localhost:5432/gymcrm_dev` y
  `Seguridad | JWT HS256 vence a los PT30M (emisor=gym-crm) | bloqueo: 3 login(s) fallidos -> PT5M | CORS origenes=[...]`.

Para probar `dev`, `stg` y `prod` en una sola maquina con PostgreSQL, primero se crean las tres bases
y sus usuarios (una vez, como superusuario):

```bash
psql -U postgres -v dev_password=... -v stg_password=... -v prod_password=... -f scripts/postgresql/create-databases.sql
```

Despues se elige el perfil al arrancar (en PowerShell: `$env:DB_PASSWORD="..."`, etc.). El secreto de
los tokens se genera, por ejemplo, con `openssl rand -base64 48`:

```bash
DB_PASSWORD=... JWT_SECRET=... java -jar target/gym-crm-1.0-SNAPSHOT.jar --spring.profiles.active=dev
```

```bash
DB_HOST=localhost DB_USERNAME=gymcrm_prod DB_PASSWORD=... JWT_SECRET=... CORS_ALLOWED_ORIGINS=https://app.example.com \
  java -jar target/gym-crm-1.0-SNAPSHOT.jar --spring.profiles.active=prod
```

> **Si ya tenias usuarios en `dev`/`stg`/`prod` de antes de este modulo:** sus passwords quedaron
> guardados en texto plano y ya no sirven (el login los compara contra un hash). El seed de `import.sql`
> ya trae hashes; para filas existentes hay que re-hashearlas (p. ej. con `pgcrypto`:
> `update users set password = crypt(password, gen_salt('bf', 10))`, que produce hashes `$2a$` que
> Spring verifica).

## Actuator: health y metricas

### Health indicators propios (`/actuator/health`)

Se suman a los de Boot (`db`, `diskSpace`, `ping`):

| Componente | Que verifica | Estados |
|---|---|---|
| `databaseLatency` | Cuanto tarda la base en entregar y validar una conexion, contra un umbral por entorno (`gymcrm.health.database.max-latency`). Boot ya informa si la base responde; este indicador mide ademas cuanto tarda. | `UP` dentro del umbral · `DEGRADED` (estado propio) por encima: la app sigue atendiendo y responde HTTP 200 · `DOWN` si no valida o falla la conexion: HTTP 503 |
| `trainingTypeCatalog` | Que el catalogo constante `training_types` este sembrado: sin tipos no se puede registrar un trainer ni agendar un training, aunque la base este arriba. | `UP` con la cantidad de tipos · `DOWN` si esta vacio o la consulta falla |
| `jms` | (De Boot) Que se pueda abrir una conexion con el broker de mensajeria. Sin broker, `gym-crm` no puede agregar trainings ni borrar trainees con trainings. Se apaga junto con la integracion (`gymcrm.integration.workload.enabled=false`). | `UP` · `DOWN` si no se puede conectar: HTTP 503 |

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
| `gymcrm_logins_total{result="success"\|"failure"}` | counter | Intentos de login (un 401 y un 429 por bloqueo cuentan como `failure`). Un body invalido (400) no cuenta. | `@Counted` en `AuthController.login` |
| `gymcrm_trainings_creation_seconds_{count,sum,max}` | timer | Cantidad y duracion de las altas de training | `@Timed` en `TrainingServiceImpl.createTraining` |
| `gymcrm_users_active{role="trainee"\|"trainer"}` | gauge | Usuarios activos por rol, leidos de la base en cada scrape | `ActiveUsersMetrics` (`MeterBinder`) |

- Todas llevan las etiquetas `application="gym-crm"` y `environment="<perfil>"`.
- Los nombres estan centralizados en `MetricNames`. Los contadores y el timer aparecen a partir de su
  primer evento; el gauge, desde el arranque.
- Los contadores y el timer usan anotaciones: los aspectos de Micrometer (`CountedAspect`, `TimedAspect`,
  activados con `management.observations.annotations.enabled=true`) los registran sin tocar la logica
  de los services, igual que los aspectos de logging del modulo AOP.
- `/actuator/health`, `/info` y `/prometheus` son publicos a proposito (ver [Seguridad](#seguridad-task_spring_security)).

Para verlas en Prometheus, con la app corriendo en el puerto 8080:

```bash
prometheus --config.file=monitoring/prometheus.yml
```

y en http://localhost:9090 consultar, por ejemplo, `gymcrm_users_active` o
`rate(gymcrm_logins_total{result="failure"}[5m])`.

## Seguridad (Task_Spring_Security)

Spring Security 6 sobre una API **stateless**: sin `HttpSession`, sin cookies y sin formulario de
login. Cada request se autentica sola con un **JWT** en la cabecera `Authorization: Bearer <token>`.

| # | Requisito del enunciado | Como se resuelve | Donde |
|---|---|---|---|
| 1 | Autenticacion en todos los endpoints salvo el alta de Trainer/Trainee, con usuario y password | `anyRequest().authenticated()`. Publicos: `POST /api/trainees`, `POST /api/trainers` y `POST /api/auth/login` (que es lo que entrega el token) | `SecurityConfig` |
| 2 | Passwords con salt y hash | **BCrypt**, costo 10: una sal aleatoria de 128 bits **por hash**, guardada dentro del resultado (`$2a$10$<sal><hash>`, 60 caracteres). Dos usuarios con el mismo password quedan con hashes distintos | `SecurityConfig.passwordEncoder`, `UserFactory`, `import.sql` |
| 3 | Login | `POST /api/auth/login` → `AuthenticationManager` → `DaoAuthenticationProvider` + `GymUserDetailsService` + `PasswordEncoder` | `SecurityConfig`, `AuthenticationServiceImpl` |
| 4 | Brute force: 3 logins fallidos bloquean 5 minutos | Contador por username con reloj inyectable; bloqueado = **429** + `Retry-After` | `InMemoryLoginAttemptService` |
| 5 | Logout, configurado en Spring Security | `POST /api/auth/logout` por el DSL `.logout(...)`: revoca el `jti` del token | `SecurityConfig`, `RevokeTokenLogoutHandler`, `RevokedTokenStore` |
| 6 | Bearer token (JWT) en el alta de perfil y en el login | Los dos devuelven `token`; el resto de la API lo exige | `JwtService`, `JwtAuthenticationFilter` |
| 7 | CORS | `CorsConfigurationSource` a partir de `gymcrm.security.cors.*`; se resuelve antes de autenticar | `SecurityConfig`, `CorsProperties` |
| Nota 1 | Username y password se generan igual que en el modulo anterior | `CredentialsGenerator` no se toco: `firstName.lastName` (+ serial) y 10 caracteres alfanumericos | `CredentialsGenerator` |
| Nota 2 | Todo salvo el alta, solo tras autenticar | La cadena de filtros rechaza (401) antes de llegar a un controller; los services ya no reciben credenciales | `SecurityConfig` |

### Flujo

```
POST /api/trainees ──► 201 {username, password, token}      el password generado se ve UNA vez
POST /api/auth/login {username, password} ──► 200 {token, tokenType:"Bearer", expiresIn:1800}
GET  /api/...   Authorization: Bearer <token>  ──► 200
POST /api/auth/logout  Authorization: Bearer <token> ──► 204   (ese token deja de valer)
```

- **El alta** devuelve ademas del `username` y el `password` generados un `token`, para que el usuario
  recien creado ya pueda usar la API sin hacer login. En la base queda solo el **hash**: no existe
  endpoint ni consulta que devuelva el password original.
- **El login** valida contra el hash. Un username inexistente y un password incorrecto devuelven
  exactamente la misma respuesta (**401**, mismo mensaje), y Spring calcula igual un hash falso para
  que tampoco se distingan por el tiempo de respuesta.
- **Cambio de password** (`PUT /api/auth/password`): exige el token **y** el password actual, y solo se
  puede cambiar el del propio usuario (otro `username` en el body: **403**). Tiene el mismo bloqueo por
  fuerza bruta que el login: si no, un token robado serviria para adivinar el password.
- Cada usuario opera solo sobre su propio perfil (otro username en el path: **403**).
  `POST /api/trainings` lo puede agendar el trainee **o** el trainer de ese training.
- Una cuenta **desactivada** (`isActive=false`) igual puede loguearse: el modelo es self-service y solo
  ella misma puede reactivarse, asi que cerrarle el login la dejaria bloqueada para siempre.

### El token (JWT)

HS256 (HMAC-SHA256) con los claims `iss`, `sub` (username), `jti` (id unico), `iat` y `exp`. **No lleva
ningun dato sensible**: el payload de un JWT va en Base64, no cifrado. Vence a los **30 minutos**
(`gymcrm.security.jwt.expiration`). Se rechaza (**401**, siempre el mismo mensaje generico) si: falta,
no es `Bearer`, la firma no coincide, esta firmado con otra clave o con otro algoritmo (incluido
`alg=none`), el emisor no es `gym-crm`, vencio, o fue revocado. La respuesta lleva
`WWW-Authenticate: Bearer` (RFC 6750). Un token invalido en un endpoint **publico** (alta, login) se
ignora en vez de romperlo.

El secreto de firma (`JWT_SECRET`, minimo 32 caracteres) **nunca esta en el repo**: dev/stg/prod
exigen la variable (sin ella no arranca) y local genera una clave efimera, de modo que no hay ningun
secreto con el que alguien pueda fabricar tokens.

### Proteccion contra fuerza bruta

- **3 logins fallidos → el username queda bloqueado 5 minutos** (`gymcrm.security.login-attempts.*`).
  El tercer intento todavia responde 401; desde el cuarto, **429 Too Many Requests** con
  `Retry-After: <segundos>`, **aun con el password correcto**: bloqueado no se mira el password,
  si no el bloqueo no frenaria nada.
- Se cuenta por el username que se *intento*, exista o no, asi que el bloqueo no revela que usuarios
  existen. Un login exitoso borra los fallos acumulados; los fallos viejos (mas de 5 minutos) se olvidan.
- El bloqueo frena **nuevos logins**; no invalida tokens ya emitidos.
- **El limite se sostiene con requests en paralelo.** Verificar un password (BCrypt) tarda decenas de
  milisegundos; si el servicio chequeara el bloqueo, verificara y recien despues contara el fallo, N
  requests simultaneos pasarian el chequeo a la vez y un atacante probaria N passwords en vez de 3. Por
  eso "esta bloqueado?" y "cuento este intento" son **una sola operacion atomica** (`beginAttempt`) que
  corre *antes* de verificar, y el acierto borra el contador. Verificado con 20 logins incorrectos
  simultaneos contra el mismo usuario sobre el jar real: exactamente 3 respuestas 401 y 17 respuestas 429.
- Los contadores viven en memoria detras de la interfaz `LoginAttemptService` (ver limitaciones).
  Se prueba con un reloj falso: el bloqueo de 5 minutos se verifica sin esperar.

### Logout

`POST /api/auth/logout` con el token. Lo atiende el `LogoutFilter` de Spring Security
(`.logout(...)` en `SecurityConfig`), no un controller: revoca el `jti` del token, que desde ese momento
da 401 aunque no haya vencido. Solo revoca **ese** token (otras sesiones del mismo usuario siguen
validas). Sin token valido responde 401, como cualquier endpoint protegido. La lista de revocados solo
guarda el `jti` hasta que el token vence por si solo, asi que no crece sin limite.

### CORS

Por defecto **no se permite ningun origen**: una pagina de otro sitio no puede llamar a la API desde un
navegador hasta que el entorno liste su origen en `gymcrm.security.cors.allowed-origins`
(`CORS_ALLOWED_ORIGINS` en stg/prod). Metodos `GET, POST, PUT, PATCH, DELETE, OPTIONS`; cabeceras
`Authorization, Content-Type, Accept`; se exponen `X-Transaction-Id, Retry-After, Location,
WWW-Authenticate`; el preflight se cachea 1 hora. **Sin credenciales CORS** (`allowCredentials=false`):
el token viaja en una cabecera, no en cookies. El preflight (`OPTIONS`) se resuelve antes de autenticar,
asi que no necesita token. CSRF esta desactivado a proposito: protege a los clientes que se autentican
con una cookie que el navegador adjunta solo, y aca la credencial es una cabecera que un sitio malicioso
no puede inyectar.

### Endpoints sin token

Solo `POST /api/trainees`, `POST /api/trainers` y `POST /api/auth/login` de la API. Ademas, por ser
infraestructura y no API: la documentacion (Swagger UI y `/v3/api-docs`, para poder cargar la pagina y
usar su boton *Authorize*) y `/actuator/health`, `/info` y `/prometheus` (liveness/readiness y el scrape
de Prometheus, que no manda tokens). Conviene restringir estos ultimos por red en un despliegue real.
Cualquier otra ruta, **exista o no**, responde 401 sin token: no se revela que rutas existen.

### Limitaciones conocidas

- **Estado en memoria:** los bloqueos y los tokens revocados son de **una instancia** y se pierden al
  reiniciar (un reinicio levanta los bloqueos y reactiva tokens revocados hasta su `exp`). Para varias
  instancias se reemplaza `InMemoryLoginAttemptService` / `InMemoryRevokedTokenStore` por una
  implementacion sobre Redis o la base; el resto depende de las interfaces. Una version en la base
  tiene que escribir en una transaccion `REQUIRES_NEW`, porque el fallo de login revierte la transaccion.
- **Un token vale hasta su `exp` salvo logout:** cambiar el password o borrar la cuenta no revoca los
  tokens ya emitidos (el TTL de 30 minutos acota el riesgo). No hay refresh token: al vencer, se vuelve
  a loguear.
- **El bloqueo es por username:** quien conozca un username puede bloquearlo 5 minutos con 3 intentos
  (es inherente al requisito), y no frena probar un mismo password contra muchos usernames. Un limite
  por IP en el borde (gateway/proxy) es el complemento natural.
- **HTTPS:** la app habla HTTP; el TLS se termina delante. Es obligatorio: un Bearer token es una
  credencial.

## Endpoints

| # | Metodo y ruta | Auth | Exito | Errores |
|---|---|---|---|---|
| 1 | `POST /api/trainees` | no | 201 + `Location` | 400 |
| 2 | `POST /api/trainers` | no | 201 + `Location` | 400, 404 (especialidad desconocida) |
| 3 | `POST /api/auth/login` | no (body) | 200 + token | 400, 401, 429 |
| 4 | `PUT /api/auth/password` | Bearer + body | 200 | 400, 401, 403, 429 |
| 5 | `GET /api/trainees/{username}` | Bearer | 200 | 401, 403, 404 |
| 6 | `PUT /api/trainees/{username}` | Bearer | 200 | 400, 401, 403, 404 |
| 7 | `DELETE /api/trainees/{username}` | Bearer | 200 | 401, 403, 404 |
| 8 | `GET /api/trainers/{username}` | Bearer | 200 | 401, 403, 404 |
| 9 | `PUT /api/trainers/{username}` | Bearer | 200 | 400, 401, 403, 404 |
| 10 | `GET /api/trainees/{username}/unassigned-trainers` | Bearer | 200 | 401, 403 |
| 11 | `PUT /api/trainees/{username}/trainers` | Bearer | 200 | 400, 401, 403, 404 |
| 12 | `GET /api/trainees/{username}/trainings?periodFrom&periodTo&trainerName&trainingType` | Bearer | 200 | 400, 401, 403 |
| 13 | `GET /api/trainers/{username}/trainings?periodFrom&periodTo&traineeName` | Bearer | 200 | 400, 401, 403 |
| 14 | `POST /api/trainings` | Bearer | 200 | 400, 401, 403, 404 |
| 15 | `PATCH /api/trainees/{username}/status` | Bearer | 200 | 400, 401, 403, 404, 409 |
| 16 | `PATCH /api/trainers/{username}/status` | Bearer | 200 | 400, 401, 403, 404, 409 |
| 17 | `GET /api/training-types` | Bearer | 200 | 401 |
| + | `POST /api/auth/logout` (Spring Security) | Bearer | 204 | 401 |

- Campos requeridos/opcionales y nombres de request/response: los del PDF de REST (los esquemas
  completos estan en Swagger UI), mas el `token` que agrega el modulo de seguridad en 1, 2 y 3. Fechas
  `yyyy-MM-dd`, duracion numerica (minutos), `isActive` booleano.
- En 6, 9 y 11 el username del **path** identifica el perfil; un `username` en el body se ignora
  (el username no se puede cambiar, Nota 7).
- Las respuestas 200 sin cuerpo son las que el PDF define como "200 OK".

## Ejemplos (curl)

```bash
# Alta (sin token): devuelve el username y el password generados y un token Bearer
curl -X POST http://localhost:8080/api/trainees -H 'Content-Type: application/json' \
  -d '{"firstName":"Ana","lastName":"Garcia","dateOfBirth":"1999-05-01","address":"Calle 1"}'
# {"username":"Ana.Garcia","password":"<10 caracteres>","token":"<jwt>"}

# Login con un usuario sembrado: credenciales siempre en el body, nunca en la URL
curl -X POST http://localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"John.Doe","password":"aB3dE9fG1h"}'
# {"token":"<jwt>","tokenType":"Bearer","expiresIn":1800}

# Con el token, perfil propio
TOKEN=<jwt>
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/trainees/John.Doe
# {"firstName":"John","lastName":"Doe","dateOfBirth":"1995-05-10","address":"123 Main St","isActive":true,
#  "trainersList":[{"trainerUsername":"Mike.Smith","trainerFirstName":"Mike","trainerLastName":"Smith","trainerSpecialization":"FITNESS"}]}

# Sin token: 401
curl -i http://localhost:8080/api/trainees/John.Doe     # HTTP 401, WWW-Authenticate: Bearer

# Cambio de password: token + password actual
curl -X PUT http://localhost:8080/api/auth/password -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"username":"John.Doe","oldPassword":"aB3dE9fG1h","newPassword":"NuevaClave123"}'

# Activar/desactivar: la segunda vez con el mismo valor da 409 (no idempotente)
curl -X PATCH http://localhost:8080/api/trainees/John.Doe/status -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"isActive":false}'

# Logout: el token deja de valer (204; usarlo de nuevo da 401)
curl -i -X POST http://localhost:8080/api/auth/logout -H "Authorization: Bearer $TOKEN"
```

Para ver el bloqueo: tres logins con un password incorrecto devuelven 401, y el cuarto (aunque sea con el
password correcto) devuelve `429` con `Retry-After: 300`.

## Errores

Todos los errores son `application/problem+json` (RFC 9457) e incluyen el `transactionId` de la
request, para ubicar sus lineas en el log. Tambien los que resuelve la cadena de seguridad (401, 403,
429), no solo los de los controllers:

```json
{"type":"about:blank","title":"Conflict","status":409,"detail":"El usuario ya esta inactivo",
 "instance":"/api/trainees/Ana.Garcia/status","transactionId":"571d2532-676a-48ca-9690-03671fae7a28"}
```

| Status | Cuando |
|---|---|
| 400 | Falta un campo obligatorio, formato invalido (fecha, JSON mal formado, tipo) o validacion de negocio. El body trae `errors` con el detalle por campo. |
| 401 | Falta el token Bearer o es invalido, vencido o fue revocado (con `WWW-Authenticate: Bearer`); o, en el login y el cambio de password, credenciales incorrectas. |
| 403 | El usuario autenticado no puede operar sobre ese perfil / ese training. |
| 404 | El recurso referenciado no existe (perfil, trainer, trainee, especialidad). |
| 405 / 415 | Metodo HTTP o `Content-Type` no soportado. |
| 409 | Activar/desactivar un perfil que ya esta en ese estado. |
| 429 | Usuario bloqueado por 3 logins fallidos; `Retry-After` indica los segundos de espera. |
| 500 | Error inesperado: mensaje generico al cliente; el detalle queda solo en el log del servidor. |

## Idempotencia y semantica HTTP

| Metodo | Endpoints | Semantica |
|---|---|---|
| GET | 5, 8, 10, 12, 13, 17 | Seguro e idempotente. |
| PUT | 4, 6, 9, 11 | Idempotente: repetir la misma request deja el mismo estado. En el 4 repetirla devuelve 401 (el password actual ya cambio), pero el estado no cambia. `PUT .../trainers` reemplaza la lista completa; `[]` desasigna a todos. |
| DELETE | 7 | **Hard delete** con borrado en cascada de los trainings (Nota 10). Un DELETE repetido devuelve **404**: el token del dueño sigue vigente hasta su vencimiento pero el perfil ya no existe. No filtra que usernames existen: el path siempre es el del propio usuario (otro username es 403 exista o no). El estado del servidor no cambia, asi que sigue siendo idempotente. |
| PATCH | 15, 16 | **No idempotente** por requisito (Nota 9): pedir el estado en el que ya esta devuelve 409. |
| POST | 1, 2, 3, 14 | No idempotente: crea un recurso (1, 2, 14) o valida una credencial (3, que ademas emite un token distinto cada vez). `POST /api/auth/logout` revoca el token. |

## Reglas de negocio

- **Credenciales generadas (Nota 1):** username `firstName.lastName`, con numero de serie si ya
  existe (`John.Smith`, `John.Smith1`); password aleatorio de 10 caracteres alfanumericos. Esa regla
  no cambio con la seguridad: solo cambio que el password se guarda hasheado.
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
   INFO  RequestResponseLoggingFilter [txId=a3b32b85-...] - HTTP POST /api/auth/login | request: {"username":"Ana.Garcia","password":"***"} | response status: 200 | response: {"token":"***","tokenType":"Bearer","expiresIn":1800}
   INFO  RequestResponseLoggingFilter [txId=8a079eb3-...] - HTTP GET /api/trainees/John.Doe | request:  | response status: 401 | response: {"type":"about:blank","title":"Unauthorized","status":401,...}
   ```

   Estos dos filtros corren **antes** que la cadena de Spring Security: asi los requests que ella misma
   rechaza (401, 403, 429, preflight CORS) tambien llevan `transactionId` y quedan en el log.
3. **Eventos de seguridad:** login exitoso (`INFO`), credenciales invalidas con el username (`WARN`),
   usuario que queda bloqueado y hasta cuando (`WARN`), intento rechazado por bloqueo (`WARN`), token
   rechazado con su motivo `EXPIRED`/`INVALID`/`REVOKED` (`WARN`), logout con el username (`INFO`),
   password cambiada (`INFO`).

Niveles: `DEBUG` detalle interno de los services, `INFO` una linea por request y eventos de negocio,
`WARN` requests rechazados, autenticaciones fallidas y health indicators en `DOWN`/`DEGRADED`,
`ERROR` errores inesperados (500) con stack trace. El nivel de `com.gymcrm` depende del perfil
(`DEBUG` en local/dev, `INFO` en stg/prod). Las rutas `/actuator/**` no pasan por el log por request:
Prometheus scrapea cada 15 s y cada respuesta es el texto completo de las metricas.

El eco SQL de Hibernate (`spring.jpa.show-sql`) esta **apagado**: encendido imprime las filas de
`import.sql` al arrancar y una linea por consulta de cada request. Para depurar el SQL:
`java -jar target/gym-crm-1.0-SNAPSHOT.jar --logging.level.org.hibernate.SQL=DEBUG`
(cada sentencia sale con su `txId`).

**Sin datos sensibles:** `password`, `oldPassword`, `newPassword` y **`token`** se enmascaran (`***`) en
JSON y en el query string (defensa extra: ningun endpoint pone hoy un secreto ahi, justamente por esto);
un cuerpo que no es JSON valido no se loguea; las cabeceras (incluida `Authorization`) nunca se loguean;
el `toString()` de `User`, `LoginRequest`, `ChangePasswordRequest`, `LoginResponse`,
`RegistrationResponse`, `Registered`, `IssuedToken` y `JwtProperties` oculta password, token o secreto;
los mensajes de error de parseo no se vuelcan al log; el log de arranque no imprime el secreto de
firma. Los hashes BCrypt tampoco aparecen en ningun log.

## Documentacion Swagger (Nota 19)

El enunciado pide anotaciones "Swagger 2". Swagger 2 (Springfox) no funciona con Spring Boot 3
(migracion `javax` a `jakarta` y `AntPathMatcher` eliminado en Spring 6), asi que se documenta con
**springdoc-openapi** y las anotaciones `io.swagger.v3.oas.annotations` (`@Tag`, `@Operation`,
`@ApiResponses`, `@Parameter`, `@Schema`). Cada endpoint declara solo los codigos que realmente
puede devolver; los protegidos con el token se marcan con candado y el boton *Authorize* de Swagger UI
(esquema `bearerAuth`: se hace login, se pega el token y se prueba el resto). El logout lo atiende un
filtro y no un controller, asi que se agrega a la documentacion a mano (`OpenApiConfig`).

## Tests y cobertura

```bash
mvn test
```

- **871 tests:** 617 unitarios (Mockito), de slice de controllers (`@WebMvcTest` + `MockMvc`) y de
  integracion sobre el contexto real (`SecurityIntegrationTest`, `RestApiIntegrationTest`,
  `ActuatorIntegrationTest`, `GymCrmIntegrationTest`, `ConsoleRunnerTest`, `WorkloadMessagingIntegrationTest`), mas
  **254 escenarios Cucumber de componente** (`src/test/resources/features`, lanzados por `CucumberComponentTest`): la
  aplicacion real, por HTTP, con casos positivos, negativos y limites. Se pueden correr por separado y por etiqueta
  (`scripts/cucumber.sh gym-crm "@login"`); ver "Pruebas" en el README de la raiz.
- **Integracion con trainer-workload-service:** `JmsTrainerWorkloadClientBrokerTest` y `WorkloadMessagingIntegrationTest` usan un
  broker ActiveMQ REAL dentro de la JVM (`EmbeddedTestBroker`) para leer lo que llega a la cola y provocar timeouts de
  confirmacion, caidas y credenciales rechazadas; verifican el rollback, la compensacion y la reconexion.
  `WorkloadBrokerDownIntegrationTest` verifica el 503 con el broker caido. `NoServerErrorsFuzzTest` exige que ninguna entrada
  hostil produzca un 5xx.
- `SecurityIntegrationTest` prueba cada requisito del modulo de seguridad de punta a punta, con un
  **reloj controlable** (nadie espera 5 minutos): matriz de endpoints publicos y protegidos, 401 en
  formato ProblemDetail con `transactionId`, token adulterado / de otra clave / `alg=none` / vencido,
  hash BCrypt en la base, bloqueo a los 3 fallos y desbloqueo a los 5 minutos exactos, logout, CORS.
  `BruteForceConcurrencyTest` y `InMemoryLoginAttemptServiceTest` prueban el limite bajo concurrencia.
- `RestApiIntegrationTest` recorre la API completa sin mocks: los 17 endpoints y las notas del PDF
  (cascade delete, autenticacion antes de resolver referencias, ausencia de passwords y tokens en los
  logs, Swagger con sus endpoints y codigos). Cada clase de integracion usa su propia base H2.
- **Cobertura JaCoCo:** 98,9 % de lineas (el build exige un minimo de 80%); las clases de seguridad
  estan al 100%. Reporte en `target/site/jacoco/index.html` despues de `mvn test`.
- Los tests son independientes: los JUnit pasan con orden aleatorio de metodos y de clases, y cada escenario Cucumber crea sus
  propios usuarios (con un sufijo propio), asi que ninguno depende de otro ni del orden en que corran.

## Estructura

```
src/main/java/com/gymcrm
  controller/    RestControllers: Auth, Trainee, Trainer, Training, TrainingType
  dto/           requests/responses como records con Bean Validation
  mapper/        entidad -> DTO
  service/       logica de negocio (@Transactional); AuthenticationService, UserFactory (hashea al dar de alta)
  dao/           acceso a datos con EntityManager (JPQL parametrizado)
  domain/        entidades JPA
  exception/     excepciones de negocio, GlobalExceptionHandler y ProblemDetails (ProblemDetail)
  security/      SecurityConfig, GymUserDetailsService, handlers 401/403, logout, SelfAccessGuard, CORS
  security/jwt/        JwtService, JwtAuthenticationFilter, JwtConfig, RevokedTokenStore
  security/bruteforce/ LoginAttemptService (3 fallos -> 5 min)
  web/logging/   TransactionIdFilter, RequestResponseLoggingFilter, SensitiveDataRedactor
  actuator/health/   DatabaseLatencyHealthIndicator, TrainingTypeCatalogHealthIndicator
  actuator/metrics/  MetricNames, ActiveUsersMetrics (gauge)
  config/        OpenApiConfig, StartupEnvironmentLogger, RequiredSettingsValidator
  integration/workload/  publicacion de avisos en la cola: JmsTrainerWorkloadClient, TrainerWorkloadNotifier (compensacion), WorkloadMessagingConfig
  aspect/        LoggingAspect (modulo AOP)
  facade/, console/  demo de consola (opt-in)
src/main/resources
  application.properties              configuracion comun (incluye gymcrm.security.*)
  application-{local,dev,stg,prod}.properties   lo propio de cada entorno
  import.sql                          datos de demo (local y dev), passwords hasheados
  db/postgresql/                      schema.sql + data.sql (stg y prod)
monitoring/prometheus.yml             scrape de /actuator/prometheus
scripts/postgresql/                   crea las bases dev/stg/prod en un PostgreSQL local
```

Ver tambien [docs/HIBERNATE.md](docs/HIBERNATE.md) para el esquema y la capa de persistencia.
