# Gym Platform

Plataforma del Gym CRM sobre Spring Boot: el monolito original (`gym-crm`) y los dos servicios que se le suman en
`Task_Microservices`: un microservicio que calcula las horas mensuales de cada trainer
(`trainer-workload-service`) y el registro de servicios Eureka (`discovery-server`).

El repo es un **monorepo Maven**: un POM padre (`pom.xml`) que fija versiones y la regla de cobertura, y un modulo
por servicio. Los servicios **no comparten codigo**: se hablan solo por HTTP, y cada uno se construye y se arranca
por separado.

```
                         +-----------------------------+
                         |  discovery-server (Eureka)  |   :8761
                         +-------^---------------^-----+
                      se registra|               |se registra
                                 |               |
 cliente --JWT de usuario--> gym-crm ------------+----------------> trainer-workload-service
                             :8080     POST /api/trainer-workloads      :8081
                               |       JWT de servicio + circuit            |
                               |       breaker + X-Transaction-Id           |
                               v                                            v
                       H2 (local) / PostgreSQL                      H2 en memoria
```

| Modulo | Que es | Puerto |
|---|---|---|
| [`gym-crm/`](gym-crm/README.md) | API REST del gimnasio (trainees, trainers, trainings). Es el servicio original. | 8080 |
| [`trainer-workload-service/`](trainer-workload-service/) | Microservicio: recibe avisos de gym-crm y calcula las horas de cada trainer por anio y mes. | 8081 |
| [`discovery-server/`](discovery-server/) | Servidor Eureka (service discovery). | 8761 |

## Como ejecutarlo

Requisitos: **JDK 21**, Maven 3.6.3 o superior y `openssl` (Git Bash, Linux o macOS). No hay Maven Wrapper.

```bash
# 1. Construir los tres jars (con los tests: mvn clean verify)
mvn clean package -DskipTests

# 2. Un secreto compartido por gym-crm y el microservicio (minimo 32 caracteres; NUNCA va en el repo)
export SERVICE_JWT_SECRET="$(openssl rand -base64 48)"
#   PowerShell:  $env:SERVICE_JWT_SECRET = [Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Max 256 }))

# 3. Un servicio por terminal, en este orden
java -jar discovery-server/target/discovery-server-1.0-SNAPSHOT.jar
java -jar trainer-workload-service/target/trainer-workload-service-1.0-SNAPSHOT.jar
java -jar gym-crm/target/gym-crm-1.0-SNAPSHOT.jar
```

La variable `SERVICE_JWT_SECRET` tiene que existir en **las terminales de gym-crm y del microservicio** (o en las
*Run Configurations* de IntelliJ) con el mismo valor; si falta, el servicio no arranca y el mensaje la nombra.

| Que | Donde |
|---|---|
| Dashboard de Eureka (quien esta registrado) | http://localhost:8761 |
| Swagger UI de gym-crm | http://localhost:8080/swagger-ui.html |
| Swagger UI del microservicio | http://localhost:8081/swagger-ui.html |
| Metricas (incluye el circuit breaker) | http://localhost:8080/actuator/prometheus |

> **Espera ~30-60 s** tras levantar los tres antes de la primera operacion que avisa al microservicio: Eureka y el
> load balancer de gym-crm refrescan su lista de instancias cada 30 s (y cachean 35 s). Mientras `gym-crm` no ve al
> microservicio, agregar un training responde **503** ("la operacion no se realizo"), que es el comportamiento
> correcto. Para una demo se puede acelerar arrancando gym-crm con
> `--eureka.client.registry-fetch-interval-seconds=3 --spring.cloud.loadbalancer.cache.ttl=3s`.

**Probar a mano.** Las altas (`POST /api/trainees`, `POST /api/trainers`) son publicas y devuelven un token de
usuario; con el se agrega un training (`POST /api/trainings`). Para consultar las horas en el microservicio hace
falta un token de **servicio** con scope de lectura:

```bash
TOKEN=$(bash scripts/service-token.sh workload:read)         # token de servicio, 30 min
curl -H "Authorization: Bearer $TOKEN" http://localhost:8081/api/trainer-workloads/Carlos.Diaz
# o pegarlo en el boton "Authorize" de http://localhost:8081/swagger-ui.html
```

**Correr `gym-crm` solo** (sin Eureka, sin microservicio y sin el secreto), como antes de esta tarea:
`java -jar gym-crm/target/gym-crm-1.0-SNAPSHOT.jar --gymcrm.integration.workload.enabled=false --eureka.client.enabled=false`.

### Verificacion automatica de punta a punta

```bash
bash scripts/verify-platform.sh
```

Levanta los tres servicios como procesos reales (puertos 28xxx, un secreto descartable) y verifica 47 puntos con
`[OK]` / `[FALLA]` cada uno: arranque y registro en Eureka, agregar y borrar trainings, seguridad JWT, trazabilidad
entre logs, errores sin 500, la caida del microservicio con su circuit breaker, y la higiene de los logs. Devuelve
codigo 0 solo si todo pasa.

## Contrato entre los servicios

`POST /api/trainer-workloads` (lo llama gym-crm; requiere token de servicio con scope `workload:write`):

```json
{
  "trainerUsername": "John.Doe", "trainerFirstName": "John", "trainerLastName": "Doe", "isActive": true,
  "trainingDate": "2026-10-16", "trainingDuration": 60, "actionType": "ADD"
}
```

Responde `200 OK` sin cuerpo. `trainingDuration` va en **minutos** (1 a 1440). `ADD` suma esa duracion al mes de
`trainingDate`; `DELETE` la resta, sin bajar de cero (un mes que queda en cero desaparece del resumen). Un `DELETE` de
un trainer del que nunca hubo un aviso se ignora (con un `WARN`): como la base es en memoria y puede haberse
reiniciado, rechazarlo bloquearia una operacion legitima de gym-crm. Cada aviso trae los datos vigentes del trainer
(nombre y estado): se guardan los ultimos.

| Consulta (scope `workload:read`) | Respuesta |
|---|---|
| `GET /api/trainer-workloads/{username}` | `{ trainerUsername, trainerFirstName, trainerLastName, trainerStatus, years: [ { year, months: [ { month, trainingSummaryDuration } ] } ] }`; `404` si nunca hubo un aviso de ese trainer |
| `GET /api/trainer-workloads/{username}/years/{year}/months/{month}` | `{ trainerUsername, year, month, trainingSummaryDuration }` (0 si ese mes no tuvo entrenamientos) |

## Requisitos del enunciado y donde estan

| # | Requisito (`Task_Microservices`) | Implementacion | Como se prueba |
|---|---|---|---|
| 1 | Aplicacion Spring Boot separada (microservicio) | modulo `trainer-workload-service` | arranca como jar propio; `verify-platform.sh` |
| 2 | Endpoint REST que recibe username, nombre, apellido, isActive, fecha, duracion y accion ADD/DELETE; responde 200 | `TrainerWorkloadController`, `WorkloadUpdateRequest` | `TrainerWorkloadControllerTest`, `WorkloadUpdateRequestTest`, `TrainerWorkloadApiIntegrationTest` |
| 3 | Servicio que calcula el resumen mensual en una base **en memoria** con el modelo username / nombre / apellido / estado / anios (lista) / meses (lista) / duracion; y devuelve las horas de un mes | H2 en memoria + JPA: `TrainerWorkload` (agregado), `TrainerWorkloadServiceImpl`, `TrainerWorkloadMapper`; consulta de un mes | `TrainerWorkloadTest`, `TrainerWorkloadRepositoryTest`, `TrainerWorkloadServiceIntegrationTest` (incluye concurrencia) |
| 4 | El monolito llama al microservicio cada vez que se agrega o se borra un training | `TrainerWorkloadNotifier` desde `TrainingServiceImpl.createTraining` y `TraineeServiceImpl.deleteTraineeProfile` | `WorkloadIntegrationTest`, `TrainerWorkloadNotifierTest` |
| 5 | Discovery con Eureka | `discovery-server`; los dos servicios se registran y gym-crm resuelve el microservicio **por nombre** | `DiscoveryServerApplicationTest`; `verify-platform.sh` (seccion A) |
| 6 | Circuit breaker | Resilience4j en `WorkloadClientConfig` + `HttpTrainerWorkloadClient` | `HttpTrainerWorkloadClientTest` (abre, rechaza sin llamar, se recupera), `WorkloadIntegrationTest`; `verify-platform.sh` (seccion F) |
| 7 | Autorizacion con token Bearer JWT entre servicios | `ServiceTokenIssuer` (gym-crm) + Spring Security resource server con scopes (microservicio) | `ServiceTokenIssuerTest`, `SecurityIntegrationTest` (22 casos), `verify-platform.sh` (seccion C) |
| 8 | Dos niveles de log; `transactionId` que se pasa a los servicios downstream | `TransactionIdFilter` + `RequestResponseLoggingFilter` en cada servicio; cabecera `X-Transaction-Id` | `TransactionTraceIntegrationTest`, `HttpTrainerWorkloadClientTest`; `verify-platform.sh` (seccion D) |
| N1 | REST de nivel 2 de Richardson | recursos en plural (`/trainer-workloads/{username}/years/{y}/months/{m}`), verbo HTTP correcto y codigos de estado | contrato OpenAPI verificado en tests |
| N2 | Entender cuando se puede borrar un training | **Solo al borrar su trainee** (cascada, Nota 7 de Task_Hibernate): no hay endpoint de borrado de trainings ni de trainers. Por eso el borrado de un trainee manda **un `DELETE` por cada training** | `TraineeServiceImplTest`, `WorkloadIntegrationTest` |

## Criterios de evaluacion y donde estan

| # | Criterio | Pts | Evidencia |
|---|---|---|---|
| 1 | Todo lo funcional segun los requisitos; la aplicacion compila y corre sin errores | 60 | `mvn clean verify` desde una copia limpia, en orden aleatorio, en verde; `scripts/verify-platform.sh` levanta los 3 servicios reales y pasa 47/47 chequeos (matriz de requisitos arriba) |
| 2 | Codigo limpio (SOLID, KISS, DRY), patrones, excelencia de ingenieria | 10 | capas controller / service / repository / domain; puerto `TrainerWorkloadClient` con dos implementaciones (Strategy); notificador transaccional con compensacion (Saga simple); circuit breaker; constantes centralizadas (`FieldLimits`, `WorkloadScopes`); 0 imports sin usar ni restos de depuracion |
| 3 | Logging completo, con niveles, detallado y **sin datos sensibles** | 10 | dos niveles + `transactionId` propagado (ver "Logging y trazabilidad"); el secreto de servicio y los tokens no aparecen en ningun log (chequeos G de `verify-platform.sh` y `TransactionTraceIntegrationTest`) |
| 4 | Tests unitarios con >= 80 % de lineas y principios FIRST | 10 | ver "Pruebas": 98,6 % / 99,1 % / 100 % por modulo; orden aleatorio; datos propios en cada test; sin dependencia de la red ni de otros tests |
| 5 | Especificos: endpoints bien nombrados; el borrado de un trainee invoca al microservicio; timeouts manejados; contrato Swagger; **nunca un 500** por un NullPointerException u otro error | 10 | recursos en plural con el verbo correcto; `WorkloadIntegrationTest` (borrado de un trainee => un `DELETE` por training); timeout => 504 (`HttpTrainerWorkloadClientTest`); Swagger UI de los dos servicios; `NoServerErrorsFuzzTest` en cada servicio |

## Como `gym-crm` avisa al microservicio

Cada vez que se **agrega** un training (`POST /api/trainings`) o se **borra** (la unica forma es borrar su
trainee, que arrastra en cascada todos sus trainings: `DELETE /api/trainees/{username}`), `gym-crm` manda un
aviso `POST /api/trainer-workloads` (`ADD` o `DELETE`) a `trainer-workload-service`. Un trainee con N trainings
manda N avisos `DELETE`.

```
gym-crm  --->  Eureka: "donde esta trainer-workload-service?"   (load balancer del lado del cliente)
   |
   +-- POST http://<instancia>/api/trainer-workloads
        Authorization: Bearer <JWT de servicio>      X-Transaction-Id: <mismo id que el request original>
        protegido por un CIRCUIT BREAKER, con timeout de conexion (1 s) y de lectura (3 s)
```

**Modo estricto.** El aviso va *dentro* de la transaccion de `gym-crm`: el cambio y el aviso se confirman juntos o
ninguno. Si el microservicio no confirma, la operacion se **revierte** y el cliente recibe un error que dice que la
operacion no se realizo:

| Situacion | Respuesta | Que se sabe del aviso |
|---|---|---|
| Servicio caido, sin instancias en Eureka, circuito abierto, o contesta 503 | **503** | no llego: nada que deshacer |
| Se envio pero no respondio a tiempo (timeout) o se corto la conexion | **504** | **desconocido**: puede haberse aplicado |
| Respondio con otro error (token rechazado, 5xx) | **502** | respondio con error |

- **Circuit breaker (Resilience4j).** Mira las ultimas 10 llamadas; con al menos 5 y mas de 50 % de fallas, se abre y
  las llamadas siguientes fallan **al instante** (sin esperar el timeout) durante 10 s; luego deja pasar 3 de
  prueba y, si salen bien, se cierra. Cuentan como falla: no disponible, timeout y 5xx. Un 4xx **no** cuenta (el
  servicio esta vivo; el problema es del aviso o del token). Estado y llamadas se publican en
  `/actuator/prometheus` (`resilience4j_circuitbreaker_*`). Todo es configurable (`gymcrm.integration.workload.*`).
- **Compensacion.** Borrar un trainee con 3 trainings manda 3 avisos; si falla el 3ro, los 2 primeros ya se aplicaron
  en el microservicio mientras la base hace rollback. Se les manda el aviso **inverso** (un `DELETE` entregado se
  deshace con un `ADD`). Tambien se compensa si el rollback llega despues (p. ej. falla el commit).
- **Sin reintentos automaticos, a proposito.** El `POST` no es idempotente: si un timeout se reintentara y el primer
  intento si se habia aplicado, las horas se contarian dos veces. Por la misma razon, un aviso que dio *timeout* **no**
  se compensa a ciegas (podria restar horas que nunca se sumaron): queda como `ERROR` en el log
  (`RESULTADO DESCONOCIDO`) para revisarlo.
- **El `transactionId`** de cada request de `gym-crm` viaja al microservicio en la cabecera `X-Transaction-Id`.

## Seguridad entre servicios (JWT)

`gym-crm` se autentica ante `trainer-workload-service` con un token **Bearer JWT propio**, no con el del
usuario: el token de un trainee no tiene permisos sobre el microservicio y, en el borrado en cascada de un
trainee, ni siquiera hay un usuario cuyo token reutilizar.

| Claim | Valor | Para que sirve |
|---|---|---|
| `iss` | `gym-crm` | quien lo emite; el microservicio exige este valor |
| `sub` | `gym-crm` | quien llama (aparece en los logs de acceso denegado) |
| `aud` | `trainer-workload-service` | a quien va dirigido; un token valido emitido para otro destinatario se rechaza |
| `scope` | `workload:write` | permiso: registrar avisos (`POST`). Consultar (`GET`) pide `workload:read` |
| `exp` | emision + 2 minutos | vigencia corta; se emite uno nuevo por llamada, sin guardar estado |
| `jti` | UUID | identifica cada token |

- **Firma HS256** con un secreto compartido. El microservicio rechaza `alg=none`, cualquier otro algoritmo,
  tokens sin `exp` o sin `sub`, de otro emisor, de otro destinatario o sin el scope que pide la operacion
  (401 si el token no vale, 403 si vale pero le falta el scope; siempre con un `ProblemDetail` JSON y la
  cabecera `WWW-Authenticate: Bearer`). Un token en la URL (`?access_token=`) no se acepta.
- **Publico** en el microservicio: solo `/actuator/health`, `/actuator/info` y la documentacion Swagger.
- **El secreto nunca esta en el repo.** Se define con la variable de entorno `SERVICE_JWT_SECRET` (minimo 32
  caracteres, **identica en los dos servicios**) y es distinta de `JWT_SECRET`, con la que `gym-crm` firma los
  tokens de los usuarios: el microservicio nunca conoce el de los usuarios. Si falta, el servicio no arranca.

## Logging y trazabilidad (dos niveles)

- **Nivel transaccion** (un `INFO` por request, en cada servicio): que endpoint se llamo, que request llego y con que
  status y cuerpo respondio (200 o el error con su mensaje). Lo hace `RequestResponseLoggingFilter`, que corre antes
  que Spring Security: tambien deja constancia de los 401 y 403. No loguea cabeceras (el token `Authorization` no
  llega nunca al log), enmascara campos y parametros sensibles (`password`, `token`, `access_token`, `secret`) y
  falla *cerrado*: un cuerpo que no es JSON valido no se escribe.
- **Nivel operacion** (dentro del request): lo que hace cada capa: el training que se creo, el aviso entregado, el
  workload actualizado, un `DELETE` de mas, una compensacion, una transicion del circuito. Niveles: `DEBUG` detalle,
  `INFO` eventos de negocio, `WARN` rechazos y desfases recuperables, `ERROR` solo lo que pide intervencion manual.
- **`transactionId`.** `gym-crm` genera uno por request (`TransactionIdFilter`), lo pone en el MDC (aparece solo en
  *todas* las lineas del hilo, `[txId=...]`), lo devuelve en la cabecera `X-Transaction-Id` y en el cuerpo de todo
  error (`transactionId`), y **lo manda al microservicio en esa misma cabecera**. El microservicio lo **adopta** en
  vez de generar otro, asi que una operacion se sigue en los dos logs con un solo `grep`:

```bash
grep "38923a7e-9638-486b-9b56-aadaf3d68e1a" gym-crm.log trainer-workload.log
```

  Como el valor entrante termina escrito en los logs, el microservicio solo lo acepta si parece un identificador
  (letras, numeros y guiones, de 8 a 64 caracteres); cualquier otra cosa (por ejemplo saltos de linea para falsificar
  lineas de log) se descarta y se genera uno propio. La URI y el query string tambien se sanean antes de loguearse.

## Manejo de errores: ninguna entrada del cliente termina en un 500

Cada error sale como `ProblemDetail` (RFC 9457) con su `transactionId`. Un 500 queda **solo** como ultima red para
un bug que no previmos (con un mensaje fijo, sin detalles internos; el detalle va al log). Las entradas malas se
rechazan antes con su codigo: `400` (campo faltante o invalido, elemento nulo en una lista, texto mas largo que su
columna, JSON roto, accion o fecha invalidas, caracteres no permitidos), `401`, `403`, `404`, `405`, `409` (dos
operaciones simultaneas sobre lo mismo: la que pierde la carrera, p. ej. dos `DELETE` del mismo trainee, o una
restriccion de la base), `415`, `429`, `503` (la base de datos no responde) y, para la integracion, `502`, `503` y `504`.

Esto no se afirma, se **prueba**: `NoServerErrorsFuzzTest`, en cada servicio, combina cada campo de cada request con
~25 valores hostiles (nulos, tipos incorrectos, desbordes, fechas imposibles, inyecciones, cadenas de 50.000
caracteres), mas JSON roto, rutas y filtros raros, todos los metodos HTTP, tipos de contenido incorrectos y cabeceras
mal formadas, cabeceras `Accept` raras, URLs deformes y operaciones **simultaneas**, y exige que **ninguna** respuesta
sea 5xx. Encontro cuatro 500 reales, todos corregidos y fijados como tests de regresion: (1) textos mas largos que la
columna de la base (`firstName`, `address`, `trainingName`...); (2) una cabecera con salto de linea, que el firewall de
Spring Security rechazaba tarde, ya dentro de MVC; (3) **un `NullPointerException`**: `{"trainersList":[null]}` llegaba al
controller porque Bean Validation no valida elementos nulos de una lista (hoy `List<@NotNull ...>`); (4) dos `DELETE`
simultaneos del mismo trainee, donde el que perdia la carrera recibia un error de bloqueo optimista. Lo que sigue siendo
500 es solo un bug que no previmos, con mensaje fijo y sin detalles internos.

## Swagger / OpenAPI

| Servicio | UI | Contrato |
|---|---|---|
| `gym-crm` | `http://localhost:8080/swagger-ui.html` | `/v3/api-docs` |
| `trainer-workload-service` | `http://localhost:8081/swagger-ui.html` | `/v3/api-docs` |

Cada operacion documenta sus codigos de respuesta reales, el esquema de seguridad Bearer (boton *Authorize*) y la
cabecera `X-Transaction-Id` de entrada (microservicio) y de salida (los dos). Un test por servicio verifica el contrato.

## Pruebas

```bash
mvn clean verify            # los 3 modulos: tests + chequeo de cobertura (>= 80 % de lineas) + jars
mvn -pl gym-crm -am verify  # un solo modulo
```

| Modulo | Tests | Cobertura de lineas |
|---|---|---|
| `gym-crm` | 590 | 98,6 % |
| `trainer-workload-service` | 153 | 99,1 % |
| `discovery-server` | 6 | 100 % |

- **Capas:** unitarios (Mockito, sin Spring), de slice (`@WebMvcTest`, `@DataJpaTest`) y de integracion con el contexto
  completo y una base H2 real.
- **La integracion se prueba con un servidor HTTP real, no con mocks:** `FakeWorkloadServer` (el servidor de la JDK)
  permite provocar timeouts, conexiones cortadas o rechazadas y respuestas 5xx de verdad, y verificar el circuit
  breaker, el rollback y la compensacion.
- **Concurrencia:** dos avisos simultaneos del mismo trainer no pierden minutos (bloqueo de fila, y alta de trainer
  nuevo con `persist` + un reintento). Se encontro un bug real con un estres de 24 hilos x 60 rondas; esta cubierto con
  un test de regresion determinista.
- **Independencia (FIRST):** el build se verifico con orden **aleatorio** de clases y metodos
  (`-Dsurefire.runOrder=random -Djunit.jupiter.testmethod.order.default=org.junit.jupiter.api.MethodOrderer$Random`).
  Cada test usa datos propios (usernames unicos, bases H2 con nombre propio).
- **De punta a punta:** `scripts/verify-platform.sh` (ver arriba).

## Decisiones de diseno y limitaciones conocidas

- **Monorepo, sin codigo compartido.** Cada servicio es independiente y se comunica solo por HTTP. El costo es un poco
  de duplicacion deliberada de cosas transversales (filtro del `transactionId`, redactor de logs); el beneficio, que
  ningun servicio queda acoplado a las clases de otro.
- **Base en memoria con JPA (H2), no un mapa.** Cumple "in-memory DB" y deja el camino abierto a PostgreSQL cambiando
  propiedades. Los datos **se pierden al reiniciar** el microservicio (es lo que pide el enunciado), y con varias
  instancias cada una tendria su propia base: para escalar horizontalmente hay que pasar a una base compartida.
- **Modo estricto** (el aviso va dentro de la transaccion): garantiza que gym-crm y el microservicio coinciden, a costa
  de que **sin el microservicio no se pueden agregar trainings ni borrar trainees con trainings**. No hay transaccion
  distribuida entre HTTP y una base, asi que quedan dos ventanas chicas, documentadas y logueadas: el resultado ambiguo
  de un timeout, y que falle la propia compensacion. Ademas, la llamada HTTP ocurre con una conexion a la base tomada,
  hasta el timeout de lectura (3 s); el circuit breaker limita ese costo cuando el servicio esta caido.
- **Secreto simetrico (HS256) compartido** entre los dos servicios. Con RS256 el microservicio tendria solo la clave
  publica y no podria emitir tokens. No se guardan los `jti` usados: la proteccion contra repeticion es la vigencia de 2
  minutos. El TLS lo termina la infraestructura.
- **El nombre y el estado (`isActive`) del trainer en el microservicio se actualizan solo cuando llega un aviso.** El
  enunciado pide avisar al agregar o borrar un training, no al editar un trainer; si un trainer cambia su nombre o se
  desactiva, el microservicio lo refleja en el proximo aviso de ese trainer, no antes.
- **El dashboard de Eureka no tiene autenticacion** (el enunciado no lo pide; en una red real se protege).
- **Propagacion de Eureka:** hasta ~1 minuto desde que un servicio arranca hasta que los demas lo ven (ver arriba).
- Los servicios de este repo no tienen Dockerfile ni docker-compose: se ejecutan como jars.

## Estructura del repositorio

```
pom.xml                      POM padre: versiones (Spring Cloud, Resilience4j, jjwt, springdoc) y regla de cobertura
scripts/
  service-token.sh           fabrica un token de servicio para probar el microservicio a mano
  verify-platform.sh         levanta los 3 servicios y verifica la plataforma completa
discovery-server/            Eureka
trainer-workload-service/    domain / repository / service / controller / dto / mapper / security / web.logging / config
gym-crm/                     el servicio original + integration/workload (cliente, circuit breaker, notificador)
```
