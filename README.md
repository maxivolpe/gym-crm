# Gym Platform

Plataforma del Gym CRM sobre Spring Boot: el monolito original (`gym-crm`) y los servicios que se le suman:
`trainer-workload-service` (calcula las horas mensuales de cada trainer), `discovery-server` (registro Eureka) y, desde
`Task_Messaging`, `message-broker` (ActiveMQ), por donde `gym-crm` le avisa al microservicio **sin llamarlo**.

El repo es un **monorepo Maven**: un POM padre (`pom.xml`) que fija versiones y la regla de cobertura, y un modulo por
servicio. Los servicios **no comparten codigo**: se hablan solo por mensajes (el contrato JSON de mas abajo), y cada uno
se construye y se arranca por separado.

```
 cliente --JWT de usuario--> gym-crm ----------------------+
                             :8080   publica un aviso      |   cola  trainer-workload.updates
                               |     (JSON, persistente)   v
                               |                  +-----------------------+
                               |                  | message-broker        |  ActiveMQ  :61616
                               |                  | (cola + DLQ por cola) |
                               |                  +-----------+-----------+
                               |                              | los retira cuando puede
                               v                              v
                       H2 (local) / PostgreSQL        trainer-workload-service  :8081   <-- GET (consulta, JWT de servicio)
                                                              |
                                                              v
                                                       H2 en memoria

   discovery-server (Eureka) :8761   <- los dos servicios se registran; ya NO se usa para llamarse (informativo)
```

| Modulo | Que es | Puerto |
|---|---|---|
| [`gym-crm/`](gym-crm/README.md) | API REST del gimnasio (trainees, trainers, trainings). Publica un aviso por cada training que se agrega o se borra. | 8080 |
| [`trainer-workload-service/`](trainer-workload-service/) | Microservicio: consume los avisos de la cola, calcula las horas de cada trainer por anio y mes, y las expone por una API de consulta. | 8081 |
| [`message-broker/`](message-broker/) | Broker ActiveMQ Classic embebido, como proceso aparte: usuario y password, mensajes en disco y una cola de mensajes muertos por cola. | 61616 |
| [`discovery-server/`](discovery-server/) | Servidor Eureka (service discovery). Informativo desde `Task_Messaging`. | 8761 |

## Como ejecutarlo

Requisitos: **JDK 21**, Maven 3.6.3 o superior y `openssl` (Git Bash, Linux o macOS). No hay Maven Wrapper ni Docker: el
broker es el modulo `message-broker`, un jar mas.

```bash
# 1. Construir los jars (con los tests: mvn clean verify)
mvn clean package -DskipTests

# 2. Secretos (NUNCA van en el repo). Uno para el broker y otro para consultar al microservicio.
export BROKER_PASSWORD="$(openssl rand -base64 24)"         # lo usan el broker, gym-crm y el microservicio
export SERVICE_JWT_SECRET="$(openssl rand -base64 48)"      # solo el microservicio (minimo 32 caracteres)
#   PowerShell:  $env:BROKER_PASSWORD = [Convert]::ToBase64String((1..24 | ForEach-Object { Get-Random -Max 256 }))

# 3. Un servicio por terminal. El orden recomendado es este, pero ya no es obligatorio (ver abajo)
java -jar message-broker/target/message-broker-1.0-SNAPSHOT.jar
java -jar trainer-workload-service/target/trainer-workload-service-1.0-SNAPSHOT.jar
java -jar gym-crm/target/gym-crm-1.0-SNAPSHOT.jar
java -jar discovery-server/target/discovery-server-1.0-SNAPSHOT.jar        # opcional: solo para ver el registro
```

Sin `discovery-server` los dos servicios loguean avisos de conexion rechazada a Eureka; se silencian con
`--eureka.client.enabled=false`. `BROKER_PASSWORD` tiene que existir (con el mismo valor) en las terminales del broker, de
gym-crm y del microservicio, o en sus *Run Configurations* de IntelliJ; si falta, el servicio no arranca y el mensaje la
nombra.

**El orden de arranque ya no importa.** El microservicio puede arrancar *antes* que el broker (su API HTTP anda, su
`/actuator/health` da 503 por el broker y el consumidor se conecta solo cuando aparece) y puede estar caido mientras
`gym-crm` sigue operando: los avisos esperan en la cola, en disco, y se procesan cuando vuelve.

| Que | Donde |
|---|---|
| Swagger UI de gym-crm | http://localhost:8080/swagger-ui.html |
| Swagger UI del microservicio (consultas) | http://localhost:8081/swagger-ui.html |
| Dashboard de Eureka (quien esta registrado) | http://localhost:8761 |
| Health de cada servicio (incluye el broker) | http://localhost:8080/actuator/health , http://localhost:8081/actuator/health |
| Metricas | http://localhost:8080/actuator/prometheus |

**Probar a mano.** Las altas (`POST /api/trainees`, `POST /api/trainers`) son publicas y devuelven un token de usuario; con
el se agrega un training (`POST /api/trainings`). El aviso viaja por la cola y, un instante despues, las horas se pueden
consultar en el microservicio con un token de **servicio** (scope `workload:read`):

```bash
TOKEN=$(bash scripts/service-token.sh)                       # token de servicio, 30 min
curl -H "Authorization: Bearer $TOKEN" http://localhost:8081/api/trainer-workloads/Carlos.Diaz
# o pegarlo en el boton "Authorize" de http://localhost:8081/swagger-ui.html
```

**Correr `gym-crm` solo** (sin broker, sin microservicio y sin `BROKER_PASSWORD`), como antes de estas tareas:
`java -jar gym-crm/target/gym-crm-1.0-SNAPSHOT.jar --gymcrm.integration.workload.enabled=false --eureka.client.enabled=false`.

### Verificacion automatica de punta a punta

```bash
mvn clean package -DskipTests
bash scripts/verify-platform.sh
```

Levanta el broker, `gym-crm` y **dos instancias** del microservicio como procesos reales (puertos 28xxx, secretos
descartables) y verifica 77 puntos con `[OK]` / `[FALLA]` cada uno: arranque y registro en Eureka, avisos por la
cola, escalado entre instancias, mensajes invalidos a la DLQ, el broker y el microservicio caidos, seguridad JWT,
trazabilidad entre logs, errores sin 500 y la higiene de los logs. Devuelve codigo 0 solo si todo pasa.

## Contrato del mensaje

`gym-crm` publica en la cola `trainer-workload.updates`; el microservicio lee de la misma. Es lo unico que los dos
comparten (cada uno tiene su propia clase para el cuerpo).

Cuerpo: JSON de texto.

```json
{
  "trainerUsername": "John.Doe", "trainerFirstName": "John", "trainerLastName": "Doe", "isActive": true,
  "trainingDate": "2026-10-16", "trainingDuration": 60, "actionType": "ADD"
}
```

| Propiedad del mensaje | Valor | Para que sirve |
|---|---|---|
| `_type` | `workloadUpdate` | identificador **logico** del tipo: no viaja el nombre de una clase Java, que ataria al consumidor a las clases de gym-crm. Cada servicio lo asocia a la suya |
| `JMSXGroupID` | username del trainer | el broker entrega **todos los avisos de un trainer al mismo consumidor y en orden** (ver "Escalado") |
| `transactionId` | el del request original | para seguir una operacion en los logs de los dos servicios |
| modo de entrega | `PERSISTENT` | el broker lo guarda en disco antes de confirmar |
| `JMSMessageID` | lo asigna el broker | identifica el mensaje, y se conserva en las reentregas: el consumidor lo usa para no aplicarlo dos veces |

`trainingDuration` va en **minutos** (1 a 1440). `ADD` suma esa duracion al mes de `trainingDate`; `DELETE` la resta, sin
bajar de cero (un mes que queda en cero desaparece del resumen). Un `DELETE` de un trainer del que nunca hubo un aviso se
ignora (con un `WARN`): como la base es en memoria y puede haberse reiniciado, rechazarlo bloquearia una operacion
legitima. Cada aviso trae los datos vigentes del trainer (nombre y estado): se guardan los ultimos.

**API de consulta del microservicio** (solo lectura; scope `workload:read`):

| Consulta | Respuesta |
|---|---|
| `GET /api/trainer-workloads/{username}` | `{ trainerUsername, trainerFirstName, trainerLastName, trainerStatus, years: [ { year, months: [ { month, trainingSummaryDuration } ] } ] }`; `404` si nunca hubo un aviso de ese trainer |
| `GET /api/trainer-workloads/{username}/years/{year}/months/{month}` | `{ trainerUsername, year, month, trainingSummaryDuration }` (0 si ese mes no tuvo entrenamientos) |

## Task_Messaging: requisitos y donde estan

| # | Requisito | Implementacion | Como se prueba |
|---|---|---|---|
| 1 | Reemplazar la comunicacion REST entre microservicios por comunicacion **asincronica** con ActiveMQ | gym-crm publica con `JmsTemplate` (`JmsTrainerWorkloadClient`); el microservicio consume con `@JmsListener` (`WorkloadMessageListener`); el broker es el modulo `message-broker`. Se elimino el cliente HTTP, el circuit breaker, el load balancer y el `POST /api/trainer-workloads` | `WorkloadMessagingIntegrationTest`, `WorkloadConsumerIntegrationTest` (broker real en la JVM); `verify-platform.sh` (broker, gym-crm y 2 microservicios reales) |
| 2 | (Opcional) Dead letter queue para mensajes invalidos (falta informacion requerida) | `WorkloadMessageConverter` valida cada mensaje; el invalido va **directo** a `DLQ.trainer-workload.updates` con su cuerpo original y el motivo (`DeadLetterPublisher`) | `WorkloadMessageConverterTest`, `DeadLetterPublisherTest`, `WorkloadMessageFuzzTest`, `WorkloadConsumerIntegrationTest` |

### Criterio 5 de la rubrica (10 pts)

| Criterio especifico | Como se cumple |
|---|---|
| **Manejo de errores de los mensajes** | Tres destinos claros. (a) *Invalido* (JSON roto, sin tipo, informacion requerida ausente): va directo a la DLQ, sin reintentos inutiles, con `dlqReason`. (b) *Falla pasajera* al aplicarlo (p. ej. la base no responde): la sesion hace rollback y el broker lo reentrega con espera creciente (0,5 s, 1 s, 2 s... tope configurable); agotados los reintentos, el broker lo manda a la **misma** DLQ. (c) *Entrega repetida* (el servicio aplica el aviso y se cae antes de confirmarle al broker): el `JMSMessageID` queda marcado en la misma transaccion que el cambio, y la reentrega se ignora. Si publicar en la DLQ falla, el original no se confirma: nunca se pierde un mensaje |
| **Configuracion JMS por entorno (perfiles)** | `local` / `dev` / `stg` / `prod` en los tres modulos que hablan con el broker: ver "Perfiles y entornos"; cada perfil se resuelve y se verifica en `ProfileConfigurationTest` (gym-crm y microservicio), sin necesitar un broker |
| **Escalado horizontal de los consumidores** | Competing consumers sobre una sola cola: `gymcrm.workload.messaging.consumers` hilos por instancia, y se levantan mas instancias del servicio. El `JMSXGroupID` (= trainer) mantiene **todos los avisos de un trainer en un solo consumidor y en orden**, asi que escalar no desordena un `ADD` y el `DELETE` que lo compensa. Verificado con 2 instancias reales (cada trainer lo atendio una sola) y con un test que, sin el grupo, falla |
| **JSON para la serializacion** | `MappingJackson2MessageConverter` (Spring) en modo texto, con el `ObjectMapper` de Boot. El tipo viaja como identificador logico (`_type`) y el conversor **solo acepta ese**: Spring, ante un identificador desconocido, lo toma como un nombre de clase y la instancia (lo encontro `WorkloadMessageFuzzTest`) |
| **ActiveMQ administrado por Spring, no por primitivas JMS** | `spring-boot-starter-activemq` autoconfigura la conexion (`spring.activemq.*`); el codigo de produccion usa solo `JmsTemplate`, `@JmsListener`, `DefaultJmsListenerContainerFactory` y `MessageConverter`. No abre conexiones, sesiones ni productores o consumidores a mano |

## Como `gym-crm` avisa al microservicio

Cada vez que se **agrega** un training (`POST /api/trainings`) o se **borra** (la unica forma es borrar su trainee, que
arrastra en cascada todos sus trainings: `DELETE /api/trainees/{username}`), `gym-crm` publica un aviso (`ADD` o `DELETE`)
en la cola. Un trainee con N trainings publica N avisos `DELETE`.

**Modo estricto, ahora contra el broker.** El aviso se publica *dentro* de la transaccion de `gym-crm` y se espera la
**confirmacion del broker** de que lo guardo (no la del microservicio, que lo procesa despues): el cambio y el aviso se
confirman juntos o ninguno. Si el broker no confirma, la operacion se **revierte** y el cliente recibe un error que dice
que la operacion no se realizo. Que se sabe del aviso depende de **hasta donde llego el envio**:

| Situacion | Respuesta | Que se sabe del aviso |
|---|---|---|
| Fallo antes de enviar (el broker esta caido, no contesta al conectarse, o no tiene recursos) | **503** | no se publico: nada que deshacer |
| El envio empezo pero el broker no confirmo a tiempo, o se corto la conexion | **504** | **desconocido**: puede haber quedado en la cola |
| El broker rechazo las credenciales, o el aviso no se pudo convertir a JSON | **502** | no se publico |

- **Sin esperar al microservicio.** `gym-crm` ya no depende de que `trainer-workload-service` este vivo: con el
  microservicio caido, agregar un training y borrar un trainee siguen funcionando, y los avisos se acumulan en la cola
  (en disco) hasta que el microservicio vuelve. Lo que si hace falta es el *broker*.
- **Timeouts.** Una sola propiedad (`gymcrm.integration.workload.send-timeout`: 3 s, y 5 s / 3 s / 2 s en dev / stg / prod)
  acota todas las esperas al broker: la confirmacion de cada envio, y tambien abrir la conexion y completar el saludo del
  protocolo (se agregan como `connectionTimeout` y `negotiateTimeout` a una URL `tcp://`; una `failover:(...)` se ajusta en
  la propia URL). Sin esto, un broker colgado colgaria cada request.
- **Compensacion.** Borrar un trainee con 3 trainings publica 3 avisos; si falla el 3ro, los 2 primeros ya estan en la
  cola mientras la base hace rollback. Se publica el aviso **inverso** de cada uno (un `DELETE` publicado se deshace con un
  `ADD`). Viajan con el mismo grupo (el trainer), asi que el consumidor los procesa en ese orden. Tambien se compensa si el
  rollback llega despues (p. ej. falla el commit).
- **Sin reintentos automaticos al publicar, a proposito.** Si el broker no confirmo a tiempo, reenviar podria duplicar un
  aviso que si llego. Por la misma razon, un aviso sin confirmacion (504) **no** se compensa a ciegas (podria restar horas
  que nunca se sumaron): queda como `ERROR` en el log (`RESULTADO DESCONOCIDO`) para revisarlo.
- **Reconexion.** Si el broker se cae y vuelve, `gym-crm` se reconecta solo, sin reiniciarse.
- **`/actuator/health`** incluye al broker (`jms`): con el broker caido da 503. Con la integracion apagada
  (`gymcrm.integration.workload.enabled=false`) ese indicador tambien se apaga.

## Como el microservicio consume los avisos

```
cola trainer-workload.updates --> contenedor (N consumidores, sesion transaccional)
        |
        v   WorkloadMessageConverter: lee el JSON y lo VALIDA
   +----+-------------------------------------+
   | valido                                    | invalido (JSON roto, sin tipo, falta informacion requerida)
   v                                           v
 aplica el aviso + marca el JMSMessageID     DeadLetterPublisher --> DLQ.trainer-workload.updates
 (en UNA transaccion de base)                  (cuerpo original + dlqReason, dlqOriginalQueue, dlqOriginalMessageId)
   |
   +-- falla pasajera --> rollback --> el broker reentrega (espera creciente) --> agotados los reintentos: misma DLQ
```

- **Un mensaje invalido es un resultado, no una excepcion.** El conversor devuelve `Valid` o `Invalid(cuerpo, motivo)`;
  Spring JMS no tiene un manejador de errores que pueda descartar un mensaje (eso es de Rabbit y Kafka), y lanzar haria
  que el broker reintente algo que nunca se va a poder leer. El motivo nombra los campos o el error de formato, nunca los
  valores, y no tiene saltos de linea.
- **Idempotencia.** ActiveMQ entrega *al menos una vez*. La tabla `processed_messages` guarda el `JMSMessageID` en la misma
  transaccion que el cambio de horas: "tiene marca" significa exactamente "ya se aplico".
- **Revisar la DLQ.** En la consola de ActiveMQ o con cualquier cliente JMS: cada mensaje conserva su cuerpo original (para
  corregirlo y reenviarlo a `trainer-workload.updates`) y las propiedades `dlqReason` (invalidos) o
  `dlqDeliveryFailureCause` (reintentos agotados; la causa real esta en el log del servicio).
- **Arrancar antes que el broker.** El contenedor reintenta la conexion cada 5 s: el servicio arranca y se conecta solo.

## Perfiles y entornos

Cada servicio que habla con el broker tiene `application-{local,dev,stg,prod}.properties`; el perfil por defecto es `local`
(`--spring.profiles.active=prod` para elegir otro). Las credenciales **nunca** estan en el repo: salen de variables de
entorno, y si falta una obligatoria, el servicio **no arranca** y el mensaje la nombra (`RequiredSettingsValidator`).

| | `local` (por defecto) | `dev` | `stg` | `prod` |
|---|---|---|---|---|
| Broker (`BROKER_URL`) | `tcp://localhost:61616` | igual, por defecto | **obligatoria** | **obligatoria** |
| Password (`BROKER_PASSWORD`) | obligatorio | obligatorio | obligatorio | obligatorio |
| Usuario (`BROKER_USERNAME`) | `gymcrm` por defecto | igual | igual | igual |
| gym-crm: timeout de envio | 3 s | 5 s | 3 s | 2 s |
| Microservicio: consumidores por instancia | 2 | 2 | 3 | 5 |
| Microservicio: prefetch | 5 | 5 | 5 | 10 |
| Microservicio: reintentos antes de la DLQ | 3 (0,5 s, x2, tope 10 s) | 2 (0,3 s) | 3 | 5 (tope 30 s) |

- Con mas de un broker, `BROKER_URL` usa el transporte `failover`:
  `failover:(tcp://broker1:61616,tcp://broker2:61616)?timeout=3000`.
- El broker (`message-broker`) se configura por variables: `BROKER_PASSWORD` (obligatoria), `BROKER_USERNAME`,
  `BROKER_PORT`, `BROKER_BIND_HOST` (por defecto `localhost`: para aceptar otras maquinas, `0.0.0.0`) y `BROKER_DATA_DIR`
  (carpeta de los mensajes en disco, `activemq-data/` por defecto, ignorada por git).
- Los perfiles de gym-crm para la base de datos y los JWT de usuarios estan en [su README](gym-crm/README.md#perfiles-y-entornos).

## Seguridad

- **Broker:** autenticacion obligatoria (sin acceso anonimo), un usuario de aplicacion, escucha solo en `localhost` por
  defecto y rechaza mensajes de mas de 1 MB. El password nunca se loguea: el `toString` de su configuracion lo enmascara.
- **API de consulta del microservicio:** token **Bearer JWT de servicio** HS256 con `iss=gym-crm`, `aud=trainer-workload-service`,
  `exp`, `sub` y `scope=workload:read` (hoy lo fabrica `scripts/service-token.sh`: `gym-crm` ya no llama por HTTP). Rechaza
  `alg=none`, otros algoritmos, tokens sin `exp` o sin `sub`, de otro emisor o destinatario o sin el scope: `401` si el token
  no vale, `403` si vale pero falta el scope, siempre con un `ProblemDetail` y `WWW-Authenticate: Bearer`. Un token en la URL
  (`?access_token=`) no se acepta. Publico: solo `/actuator/health`, `/actuator/info` y Swagger.
- **El secreto de servicio** (`SERVICE_JWT_SECRET`, minimo 32 caracteres) es distinto de `JWT_SECRET` (los tokens de usuarios
  de gym-crm), y solo lo conoce el microservicio. Si falta, el servicio no arranca.

## Logging y trazabilidad (dos niveles)

- **Nivel transaccion** (un `INFO` por request HTTP, en cada servicio): que endpoint se llamo y con que status y cuerpo
  respondio. Lo hace `RequestResponseLoggingFilter`, que corre antes que Spring Security: tambien deja constancia de los
  401 y 403. No loguea cabeceras (el token `Authorization` no llega nunca al log), enmascara campos y parametros sensibles
  (`password`, `token`, `access_token`, `secret`) y falla *cerrado*: un cuerpo que no es JSON valido no se escribe.
- **Nivel operacion** (dentro del request o del mensaje): lo que hace cada capa: el training que se creo, el aviso
  publicado, el aviso recibido, el workload actualizado, un mensaje enviado a la DLQ, una compensacion. Niveles: `DEBUG`
  detalle, `INFO` eventos de negocio, `WARN` rechazos y desfases recuperables, `ERROR` solo lo que pide intervencion manual.
- **`transactionId`.** `gym-crm` genera uno por request, lo pone en el MDC (aparece solo en *todas* las lineas del hilo,
  `[txId=...]`) y lo devuelve en la cabecera `X-Transaction-Id` y en el cuerpo de todo error. Ahora viaja al microservicio
  **como propiedad del mensaje**, y el consumidor lo adopta mientras procesa el aviso, asi que una operacion se sigue en los
  dos logs con un solo `grep`:

```bash
grep "38923a7e-9638-486b-9b56-aadaf3d68e1a" gym-crm.log trainer-workload.log
```

  Como el valor viene de afuera y termina escrito en los logs, solo se acepta si parece un identificador (letras, numeros y
  guiones, de 8 a 64 caracteres); cualquier otra cosa (p. ej. saltos de linea para falsificar lineas de log) se descarta y
  se genera uno propio. El motivo con el que un mensaje invalido llega a la DLQ tampoco cita el contenido recibido.

## Manejo de errores: ninguna entrada hostil termina en un error sin destino

- **API HTTP:** cada error sale como `ProblemDetail` (RFC 9457) con su `transactionId`. Un 500 queda solo como ultima red
  para un bug que no previmos (mensaje fijo; el detalle va al log). `NoServerErrorsFuzzTest`, en cada servicio, bombardea la
  API con valores hostiles, rutas y URLs deformes, todos los metodos y cabeceras mal formadas, y exige que **ninguna**
  respuesta sea 5xx.
- **Mensajes de la cola:** `WorkloadMessageFuzzTest` hace lo mismo con el conversor: cada campo del aviso con ~40 valores
  hostiles (nulos, desbordes, fechas imposibles, inyecciones, textos de 100.000 caracteres), cuerpos rotos, tipos de mensaje
  hostiles y mensajes que no son de texto. Exige que **ninguno** lance una excepcion: todo termina en `Valid` (se aplica) o
  `Invalid` (va a la DLQ). Encontro un problema real: Spring toma un identificador de tipo que no conoce como el nombre de
  una clase y la instancia; hoy el conversor solo acepta `workloadUpdate`.

## Swagger / OpenAPI

| Servicio | UI | Contrato |
|---|---|---|
| `gym-crm` | `http://localhost:8080/swagger-ui.html` | `/v3/api-docs` |
| `trainer-workload-service` | `http://localhost:8081/swagger-ui.html` | `/v3/api-docs` (solo las dos consultas) |

Cada operacion documenta sus codigos de respuesta reales (en gym-crm, tambien los 502/503/504 del broker), el esquema de
seguridad Bearer (boton *Authorize*) y la cabecera `X-Transaction-Id`. Un test por servicio verifica el contrato.

## Pruebas

```bash
mvn clean verify            # los 4 modulos: tests + chequeo de cobertura (>= 80 % de lineas) + jars
mvn -pl gym-crm -am verify  # un solo modulo
```

| Modulo | Tests | Cobertura de lineas |
|---|---|---|
| `gym-crm` | 617 | 98,6 % |
| `trainer-workload-service` | 241 | 98,6 % |
| `message-broker` | 23 | 100 % |
| `discovery-server` | 6 | 100 % |

- **Capas:** unitarios (Mockito, sin Spring), de slice (`@WebMvcTest`, `@DataJpaTest`) y de integracion con el contexto
  completo y una base H2 real.
- **La mensajeria se prueba con un broker ActiveMQ REAL dentro de la JVM** (`EmbeddedTestBroker`, con usuario y password; el del
  microservicio con la misma politica de DLQ que `message-broker`), no con mocks de JMS: permite publicar de verdad, leer lo que llego a la cola,
  hacer que el broker tarde (timeout de confirmacion), apagarlo (503) o dejar que un mensaje agote sus reintentos y aparezca
  en la DLQ. Los tests de gym-crm verifican el rollback y la compensacion; los del microservicio, la DLQ, los reintentos, la
  idempotencia y el orden por trainer con 3 consumidores.
- **Mutaciones.** Los cambios mas delicados se probaron rompiendolos a proposito y comprobando que algun test falla:
  la politica de DLQ y la autenticacion del broker, `JMSXGroupID`, la clasificacion 503/504, el chequeo de mensajes
  repetidos, la sesion transaccional y el envio de invalidos a la DLQ.
- **Concurrencia:** dos avisos simultaneos del mismo trainer no pierden minutos (bloqueo de fila, y alta de trainer nuevo con
  `persist` + un reintento); la misma entrega repetida desde 8 hilos a la vez se aplica una sola vez.
- **Independencia (FIRST):** cada test usa datos propios (usernames unicos, bases H2 con nombre propio, un broker en un
  puerto libre).
- **De punta a punta:** `scripts/verify-platform.sh` (ver arriba).

## Decisiones de diseno y limitaciones conocidas

- **Monorepo, sin codigo compartido.** Cada servicio es independiente y se comunica solo por mensajes. El costo es un poco de
  duplicacion deliberada de cosas transversales (filtro del `transactionId`, redactor de logs, el DTO del mensaje); el
  beneficio, que ningun servicio queda acoplado a las clases de otro.
- **El broker es ahora el punto del que depende `gym-crm`.** Sin el broker no se pueden agregar trainings ni borrar trainees
  con trainings (503), a cambio de no depender del microservicio. Es un broker unico y, con persistencia en disco, un aviso ya
  aceptado sobrevive a su reinicio; para alta disponibilidad hay que correr mas de uno (el transporte `failover` ya esta
  soportado en `BROKER_URL`, pero el repo trae un solo broker).
- **No es una transaccion distribuida** (no existe una entre un broker y una base). Quedan dos ventanas chicas, documentadas y
  logueadas: el resultado ambiguo de un envio sin confirmacion (504), y que falle la propia compensacion. En el primer caso
  puede quedar en la cola un aviso de un training que no existe (horas "fantasma" en el microservicio).
- **El envio ocurre con una conexion a la base tomada.** Como el aviso se confirma dentro de la transaccion, cada publicacion
  retiene la conexion hasta que el broker confirma (hasta `send-timeout`), y borrar un trainee con N trainings hace N
  confirmaciones seguidas dentro de la misma transaccion. Con el broker sano son milisegundos; con un broker lento, el pool
  de conexiones se agota antes que el tiempo: por eso el timeout es corto (2 s en prod) y es una propiedad por perfil.
- **Cada instancia del microservicio tiene su propia base H2 en memoria** (decision de `Task_Microservices`). Los consumidores
  escalan, y los grupos de mensajes mantienen a cada trainer en una sola instancia, pero los datos **no se comparten**: para
  escalar de verdad hay que pasar a una base compartida (el modelo JPA ya lo permite cambiando propiedades). Los datos se
  pierden al reiniciar el microservicio (lo pide el enunciado).
- **`processed_messages` crece sin limite** (una fila por mensaje). Con una base en memoria lo acota la vida del proceso; con
  una base persistente haria falta purgar las filas viejas (un mensaje solo se reentrega durante sus reintentos).
- **Entrega *al menos una vez***, no *exactamente una*: la idempotencia por `JMSMessageID` la hace efectiva para las horas.
  Un mensaje invalido se publica en la DLQ *antes* de confirmar el original, asi que, si el servicio cae justo en medio,
  podria quedar duplicado en la DLQ (no se pierde).
- **El nombre y el estado (`isActive`) del trainer en el microservicio se actualizan solo cuando llega un aviso**: el
  enunciado pide avisar al agregar o borrar un training, no al editar un trainer.
- **Sin TLS ni Docker.** El broker habla TCP plano en `localhost` por defecto; en una red real se protege (TLS o red privada).
  La consola web de ActiveMQ no esta incluida: la DLQ se inspecciona con un cliente JMS. El dashboard de Eureka no tiene
  autenticacion (el enunciado no lo pide).
- **Eureka quedo como pieza informativa.** Los servicios siguen registrandose (lo entregado en `Task_Microservices`), pero
  ninguna llamada depende de el.
- **Explicaciones.** [`docs/explicacion-mensajeria.html`](docs/explicacion-mensajeria.html) explica esta tarea paso a paso.
  [`docs/explicacion-microservicios.html`](docs/explicacion-microservicios.html) describe la integracion de
  `Task_Microservices` (HTTP + circuit breaker), que esta reemplazada por la de este README.

## Estructura del repositorio

```
pom.xml                      POM padre: versiones (Spring Cloud, jjwt, springdoc) y regla de cobertura
scripts/
  service-token.sh           fabrica un token de servicio para consultar el microservicio a mano
  verify-platform.sh         levanta el broker, gym-crm y 2 microservicios y verifica la plataforma completa
message-broker/              ActiveMQ embebido: BrokerConfig (auth, KahaDB, DLQ por cola), BrokerProperties
discovery-server/            Eureka
trainer-workload-service/    domain / repository / service / controller (consulta) / dto / mapper / messaging / security / web.logging / config
gym-crm/                     el servicio original + integration/workload (publicacion en la cola, notificador con compensacion)
```
