# Gym Platform

[![Tests](https://github.com/maxivolpe/gym-crm/actions/workflows/tests.yml/badge.svg)](https://github.com/maxivolpe/gym-crm/actions/workflows/tests.yml)

Proyecto que fui construyendo por etapas en la práctica de **EPAM Latam (Java React Campus, 2026)**: arrancó como
un monolito Spring Boot y terminó como una plataforma con un microservicio, mensajería y contenedores. Lo hice yo solo.

**En resumen**

- **API REST** (Spring Boot 3, Java 21) con **JWT sin estado**: el token vence a los 30 minutos, se revoca al cerrar
  sesión y las contraseñas van con BCrypt. Tests contra tokens adulterados, vencidos, revocados y con `alg=none`.
- **Bloqueo por intentos fallidos atómico** (3 fallos, 5 minutos), probado con logins simultáneos.
- **Microservicio** que calcula las horas de cada trainer y las guarda en **MongoDB**. El monolito le avisa por una
  cola de **ActiveMQ** dentro de su transacción; el consumidor es **idempotente** y los mensajes inválidos van a una
  **dead letter queue**.
- **Observabilidad:** health indicators propios, métricas de Micrometer para Prometheus y perfiles `local`, `dev`,
  `stg` y `prod` que no arrancan si falta un secreto.
- **Docker Compose** para levantar toda la plataforma.
- **~1.400 tests** (JUnit 5, Mockito, MockMvc, Cucumber) y cobertura de líneas del **98,9 %** en `gym-crm` (JaCoCo),
  más pruebas de punta a punta que levantan los servicios como procesos reales y simulan caídas del broker y de la base.

---


Plataforma del Gym CRM sobre Spring Boot: el monolito original (`gym-crm`) y los servicios que se le suman:
`trainer-workload-service` (calcula las horas mensuales de cada trainer y las guarda en **MongoDB**, desde `Task_NoSQL`),
`discovery-server` (registro Eureka) y, desde `Task_Messaging`, `message-broker` (ActiveMQ), por donde `gym-crm` le avisa al
microservicio **sin llamarlo**.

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
                                                              |   (N instancias, todas leen la misma cola)
                                                              v
                                                       MongoDB  :27017  (una base COMPARTIDA por las instancias)

   discovery-server (Eureka) :8761   <- los dos servicios se registran; ya NO se usa para llamarse (informativo)
```

| Modulo | Que es | Puerto |
|---|---|---|
| [`gym-crm/`](gym-crm/README.md) | API REST del gimnasio (trainees, trainers, trainings). Publica un aviso por cada training que se agrega o se borra. | 8080 |
| [`trainer-workload-service/`](trainer-workload-service/) | Microservicio: consume los avisos de la cola, calcula las horas de cada trainer por anio y mes, las guarda como un documento por trainer en MongoDB y las expone por una API de consulta (incluida la busqueda por nombre y apellido). | 8081 |
| [`message-broker/`](message-broker/) | Broker ActiveMQ Classic embebido, como proceso aparte: usuario y password, mensajes en disco y una cola de mensajes muertos por cola. | 61616 |
| [`discovery-server/`](discovery-server/) | Servidor Eureka (service discovery). Informativo desde `Task_Messaging`. | 8761 |

## Como ejecutarlo

Requisitos: **JDK 21**, Maven 3.6.3 o superior, `openssl` (Git Bash, Linux o macOS) y **MongoDB Community** para el
microservicio (en Windows: `winget install MongoDB.Server`, que lo deja como servicio en `localhost:27017`, sin
autenticacion). No hay Maven Wrapper ni Docker: el broker es el modulo `message-broker`, un jar mas.

```bash
# 1. Construir los jars (con los tests: mvn clean verify)
mvn clean package -DskipTests

# 2. Secretos (NUNCA van en el repo). Uno para el broker y otro para consultar al microservicio.
export BROKER_PASSWORD="$(openssl rand -base64 24)"         # lo usan el broker, gym-crm y el microservicio
export SERVICE_JWT_SECRET="$(openssl rand -base64 48)"      # solo el microservicio (minimo 32 caracteres)
#   PowerShell:  $env:BROKER_PASSWORD = [Convert]::ToBase64String((1..24 | ForEach-Object { Get-Random -Max 256 }))

# 3. Un servicio por terminal. El orden recomendado es este, pero ya no es obligatorio (ver abajo).
#    MongoDB tiene que estar corriendo (con el servicio de Windows ya lo esta). El perfil `local` usa por defecto
#    mongodb://localhost:27017/gymcrm_workload_local; para otro servidor: export MONGODB_URI=mongodb://...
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
| Health de cada servicio (incluye el broker y, en el microservicio, MongoDB) | http://localhost:8080/actuator/health , http://localhost:8081/actuator/health |
| Metricas | http://localhost:8080/actuator/prometheus |

**Probar a mano.** Las altas (`POST /api/trainees`, `POST /api/trainers`) son publicas y devuelven un token de usuario; con
el se agrega un training (`POST /api/trainings`). El aviso viaja por la cola y, un instante despues, las horas se pueden
consultar en el microservicio con un token de **servicio** (scope `workload:read`):

```bash
TOKEN=$(bash scripts/service-token.sh)                       # token de servicio, 30 min
curl -H "Authorization: Bearer $TOKEN" http://localhost:8081/api/trainer-workloads/Carlos.Diaz
# buscar por nombre y apellido (la consulta que usa el indice de MongoDB)
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8081/api/trainer-workloads?firstName=Carlos&lastName=Diaz"
# o pegarlo en el boton "Authorize" de http://localhost:8081/swagger-ui.html
```

**Correr `gym-crm` solo** (sin broker, sin microservicio y sin `BROKER_PASSWORD`), como antes de estas tareas:
`java -jar gym-crm/target/gym-crm-1.0-SNAPSHOT.jar --gymcrm.integration.workload.enabled=false --eureka.client.enabled=false`.

### Verificacion automatica de punta a punta

```bash
mvn clean package -DskipTests
bash scripts/verify-platform.sh
```

Levanta un `mongod` propio (puerto 28017, datos en una carpeta temporal: no toca el servicio de MongoDB de la maquina), el
broker, `gym-crm` y **dos instancias** del microservicio como procesos reales (puertos 28xxx, secretos descartables) y
verifica 112 puntos con `[OK]` / `[FALLA]` cada uno: arranque y registro en Eureka, avisos por la cola, escalado entre
instancias que comparten la base, mensajes invalidos a la DLQ, la busqueda por nombre y apellido, el documento, los indices y
el plan de ejecucion (`explain`) en un MongoDB real, Mongo caido y vuelto a levantar con un aviso en vuelo, el broker y el
microservicio caidos, seguridad JWT, trazabilidad y niveles de log, errores sin 500 y la higiene de los logs. Devuelve codigo 0
solo si todo pasa.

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
bajar de cero (un mes que queda en cero desaparece del resumen, y un anio sin meses, tambien). Un `DELETE` de un trainer
del que nunca hubo un aviso se ignora (con un `WARN`): puede ser un training viejo de un trainer que este servicio nunca
vio (base nueva o recien migrada), y rechazarlo bloquearia una operacion legitima de gym-crm. Cada aviso trae los datos
vigentes del trainer (nombre y estado): se guardan los ultimos.

**API de consulta del microservicio** (solo lectura; scope `workload:read`):

| Consulta | Respuesta |
|---|---|
| `GET /api/trainer-workloads/{username}` | `{ trainerUsername, trainerFirstName, trainerLastName, trainerStatus, years: [ { year, months: [ { month, trainingSummaryDuration } ] } ] }`; `404` si nunca hubo un aviso de ese trainer |
| `GET /api/trainer-workloads/{username}/years/{year}/months/{month}` | `{ trainerUsername, year, month, trainingSummaryDuration }` (0 si ese mes no tuvo entrenamientos) |
| `GET /api/trainer-workloads?firstName=&lastName=` | lista de resumenes (la misma forma que arriba) de los trainers con ese nombre y apellido **exactos**, por username; `[]` si no hay ninguno (no es un 404); `400` si falta alguno de los dos o esta vacio |

## Task_NoSQL: el microservicio guarda en MongoDB

El resumen de cada trainer es **un documento** de la coleccion `trainer_training_summaries` (antes eran filas H2 en
memoria). Ejemplo, tal cual esta en la base:

```json
{
  "_id": "John.Doe",                       // Trainer Username (es el _id: la busqueda y la actualizacion "por username")
  "firstName": "John", "lastName": "Doe",  // Trainer First / Last Name
  "status": true,                          // Trainer Status (boolean)
  "years": [ { "year": 2026, "months": [ { "month": 10, "trainingSummaryDuration": 120 } ] } ],   // Years List > Months List
  "processedMessageIds": ["ID:host-1:1:1:1:1"],   // tecnico: los ultimos 50 mensajes aplicados (ver abajo)
  "version": 4                                     // tecnico: control de concurrencia optimista
}
```

| # | Requisito de `Task_NoSQL` | Implementacion | Como se prueba |
|---|---|---|---|
| 1 | Esquema Mongo: username, nombre, apellido, status, lista de anios > lista de meses > duracion | `TrainerTrainingSummary` (`@Document`) con `YearSummary` y `MonthSummary` embebidos. `status` es `boolean`; `trainingSummaryDuration` es un numero (minutos, `int`); sin el campo `_class` de Spring Data | `TrainerTrainingSummaryTest` (reglas, sin base), `TrainerTrainingSummaryMongoMappingTest` (el documento crudo: nombres y tipos) |
| 2 | Repositorio que busca y actualiza el documento por username | `TrainerTrainingSummaryRepository`: `findByUsername`, `save` (inserta o actualiza con `@Version`) y la busqueda por nombre. Extiende `Repository`, no `MongoRepository`: solo expone lo que el servicio usa | `TrainerTrainingSummaryRepositoryTest` |
| 3.a-e | Procesar el evento: buscar al trainer; si no existe, crearlo con el anio y el mes de la fecha y la duracion; si existe, ubicar el anio y el mes (crearlos si faltan), **sumar** la duracion y guardar | `TrainerTrainingSummaryServiceImpl.updateWorkload`. `DELETE` (agregado en `Task_Microservices`) resta del mismo mes, sin bajar de cero | `TrainerTrainingSummaryServiceImplTest` (el flujo con un repositorio falso), `TrainerTrainingSummaryServiceMongoTest` (de punta a punta, con hilos reales) |
| N1 | Indice para buscar por nombre y apellido | Indice compuesto `idx_trainer_first_last_name` = `{firstName: 1, lastName: 1}`, declarado en el documento y creado al arrancar por `MongoIndexInitializer` (si no se puede crear, el servicio no arranca). La consulta que lo usa es `GET /api/trainer-workloads?firstName=&lastName=`. El username no necesita indice propio: es el `_id` | `MongoIndexInitializerTest` (nombre, claves y orden); `RealMongoIntegrationTest` y `verify-platform.sh`: el `explain` de un `mongod` real muestra **IXSCAN** con ese indice (y COLLSCAN si se busca solo por apellido, porque el indice empieza por el nombre) |
| N2 | Validaciones requeridas | Tres capas: el DTO del mensaje (`@NotBlank`, `@Positive`, `@Max(1440)`, fecha obligatoria), las reglas del documento (minutos positivos, `addExact` contra desbordes) y Bean Validation sobre el documento justo antes de guardarlo (`ValidatingMongoEventListener`): un documento invalido no llega a la base | `WorkloadUpdateRequestTest`, `WorkloadMessageFuzzTest`, `TrainerTrainingSummaryMongoMappingTest` |
| N3 / N4 | Duracion numerica; status booleano | `int trainingSummaryDuration`, `boolean active` guardado como `status` | `TrainerTrainingSummaryMongoMappingTest`, `RealMongoIntegrationTest` (tipos BSON en un servidor real) |
| N5 | Tests unitarios | ver "Pruebas" | |
| N6 | Dos niveles de logging, con el `transactionId` | ver "Logging y trazabilidad" | `TrainerTrainingSummaryServiceImplTest`, `verify-platform.sh` (secciones G e I) |

### Sin transacciones: `version` y `processedMessageIds`

MongoDB standalone no tiene transacciones entre documentos, pero **la escritura de un solo documento es atomica**. El
servicio se apoya en eso para las dos cosas que el modelo relacional resolvia con una transaccion y un bloqueo de fila:

- **Dos escritores a la vez** (una conmutacion de consumidores, dos instancias que se cruzan): el documento lleva un
  `version`. Se lee, se modifica en memoria y se guarda *solo si la version no cambio*; si cambio
  (`OptimisticLockingFailureException`), o si dos hilos creaban al mismo trainer nuevo (`DuplicateKeyException`), se **vuelve a
  leer** y se reaplica el cambio (hasta 10 intentos, con una espera corta al azar). Un cambio ajeno nunca se pisa. En la
  practica casi no pasa: los avisos de un trainer llegan en orden y al mismo consumidor (`JMSXGroupID`).
- **Mensajes repetidos** (ActiveMQ entrega *al menos una vez*): el `JMSMessageID` de cada aviso aplicado se guarda en el
  **mismo documento** que el cambio de horas (`processedMessageIds`), asi que "horas y marca" se confirman juntas o no se
  confirma ninguna. Se recuerdan los ultimos **50** por trainer: una reentrega solo puede ser de los ultimos mensajes (el que
  quedo sin confirmar al broker y los que venian por delante), y asi el documento no crece sin limite.

### Escalado: ahora si comparten los datos

Antes cada instancia tenia su propia base H2 y los trainers vivian en una sola. Ahora **todas las instancias leen y escriben la
misma base MongoDB**: cualquiera responde las consultas de cualquier trainer, y se puede agregar una instancia sin perder datos.
Los datos tambien **sobreviven a un reinicio** del microservicio.

### Manejo de errores de la base

| Situacion | Que pasa |
|---|---|
| Mongo no responde (`serverSelectionTimeout`: 3 s en local, 5 s en dev y stg, 10 s en prod, para cubrir una eleccion de primario) | La API responde **503** con `Retry-After` y el `transactionId`, nunca un 500 ni el mensaje de la base. El health del servicio pasa a DOWN. Un aviso en la cola se reintenta con espera creciente y, si Mongo vuelve a tiempo, se aplica; si se agotan los reintentos, va a la DLQ |
| Mongo vuelve | El servicio se **recupera solo**, sin reiniciarlo |
| Choque de escrituras | Se relee y se reaplica (arriba); agotados los 10 intentos, `ConcurrentWorkloadUpdateException` y el aviso vuelve a la cola |
| Falta `MONGODB_URI` en stg o prod | El servicio **no arranca** y el mensaje nombra la variable (nunca su valor: la URI trae usuario y password) |
| No se pueden crear los indices (por ejemplo, Mongo caido **al arrancar**: tras el timeout de seleccion de servidor) | El servicio **no arranca**, en vez de funcionar sin el indice y responder lento en silencio. Distinto del broker: si Mongo cae con el servicio ya funcionando, no hace falta reiniciarlo. Para arrancar sin tocar los indices: `--gymcrm.workload.mongo.ensure-indexes=false` |

### Inspeccionar la base

La instalacion de MongoDB Community no trae `mongosh`. Opciones: MongoDB Compass, o el cliente de prueba del repo,
[`scripts/probe/MongoProbe.java`](scripts/probe/MongoProbe.java) (`indexes`, `plan`, `doc`, `count`; ver su cabecera).

## Task_Messaging: requisitos y donde estan

| # | Requisito | Implementacion | Como se prueba |
|---|---|---|---|
| 1 | Reemplazar la comunicacion REST entre microservicios por comunicacion **asincronica** con ActiveMQ | gym-crm publica con `JmsTemplate` (`JmsTrainerWorkloadClient`); el microservicio consume con `@JmsListener` (`WorkloadMessageListener`); el broker es el modulo `message-broker`. Se elimino el cliente HTTP, el circuit breaker, el load balancer y el `POST /api/trainer-workloads` | `WorkloadMessagingIntegrationTest`, `WorkloadConsumerIntegrationTest` (broker real en la JVM); `verify-platform.sh` (broker, gym-crm y 2 microservicios reales) |
| 2 | (Opcional) Dead letter queue para mensajes invalidos (falta informacion requerida) | `WorkloadMessageConverter` valida cada mensaje; el invalido va **directo** a `DLQ.trainer-workload.updates` con su cuerpo original y el motivo (`DeadLetterPublisher`) | `WorkloadMessageConverterTest`, `DeadLetterPublisherTest`, `WorkloadMessageFuzzTest`, `WorkloadConsumerIntegrationTest` |

### Criterio 5 de la rubrica (10 pts)

| Criterio especifico | Como se cumple |
|---|---|
| **Manejo de errores de los mensajes** | Tres destinos claros. (a) *Invalido* (JSON roto, sin tipo, informacion requerida ausente): va directo a la DLQ, sin reintentos inutiles, con `dlqReason`. (b) *Falla pasajera* al aplicarlo (p. ej. la base no responde): la sesion hace rollback y el broker lo reentrega con espera creciente (0,5 s, 1 s, 2 s... tope configurable); agotados los reintentos, el broker lo manda a la **misma** DLQ. (c) *Entrega repetida* (el servicio aplica el aviso y se cae antes de confirmarle al broker): el `JMSMessageID` queda marcado en el mismo documento de Mongo que el cambio de horas, y la reentrega se ignora. Si publicar en la DLQ falla, el original no se confirma: nunca se pierde un mensaje |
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
 (en UN documento de MongoDB: atomico)          (cuerpo original + dlqReason, dlqOriginalQueue, dlqOriginalMessageId)
   |
   +-- falla pasajera --> rollback --> el broker reentrega (espera creciente) --> agotados los reintentos: misma DLQ
```

- **Un mensaje invalido es un resultado, no una excepcion.** El conversor devuelve `Valid` o `Invalid(cuerpo, motivo)`;
  Spring JMS no tiene un manejador de errores que pueda descartar un mensaje (eso es de Rabbit y Kafka), y lanzar haria
  que el broker reintente algo que nunca se va a poder leer. El motivo nombra los campos o el error de formato, nunca los
  valores, y no tiene saltos de linea.
- **Idempotencia.** ActiveMQ entrega *al menos una vez*. El `JMSMessageID` se guarda en `processedMessageIds`, dentro del mismo
  documento del trainer que el cambio de horas (una escritura atomica): "tiene marca" significa exactamente "ya se aplico".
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
| Microservicio: MongoDB (`MONGODB_URI`) | `mongodb://localhost:27017/gymcrm_workload_local` por defecto | `.../gymcrm_workload_dev` por defecto | **obligatoria** | **obligatoria** |
| Microservicio: espera por un servidor de Mongo | 3 s | 5 s | 5 s | 10 s (cubre una eleccion de primario) |
| gym-crm: timeout de envio | 3 s | 5 s | 3 s | 2 s |
| Microservicio: consumidores por instancia | 2 | 2 | 3 | 5 |
| Microservicio: prefetch | 5 | 5 | 5 | 10 |
| Microservicio: reintentos antes de la DLQ | 3 (0,5 s, x2, tope 10 s) | 2 (0,3 s) | 3 | 5 (tope 30 s) |

- `MONGODB_URI` trae usuario y password en stg y prod (`mongodb://usuario:password@host:27017/base?authSource=admin`; con un
  replica set, todos sus miembros y `&replicaSet=...`): sale solo de la variable de entorno, nunca se loguea (solo el nombre de
  la base) y los mensajes de error nombran la variable, no su valor. Los avisos de la cola se aplican con la misma politica de
  reintentos si Mongo no responde un momento (tabla de arriba).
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
- **En el microservicio, para cada aviso de la cola** (`Task_NoSQL`, Note 6). *Nivel transaccion* (`INFO`): una linea por
  aviso, `Aviso procesado: resultado=APPLIED|DUPLICATE|IGNORED, trainer=..., accion=..., minutos=..., periodo=..., mensaje=...,
  intentos=..., N ms`. *Nivel operacion* (`DEBUG`, con `WORKLOAD_LOG_LEVEL=DEBUG`): cada paso interno (`Buscando el resumen
  del trainer`, `se crea uno nuevo`, `Periodo 2026-10: 60 min -> 90 min (ADD 30 min)`, `guardado (version 3)`, un conflicto de
  concurrencia con su causa). Los comandos crudos que viajan a Mongo se ven con
  `logging.level.org.springframework.data.mongodb.core.MongoTemplate=DEBUG`. Todas las lineas llevan el `[txId=...]` del
  mensaje, y solo contienen usernames, ids y numeros: nunca la URI de Mongo ni sus credenciales (de la base solo se loguea
  el nombre).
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
| `trainer-workload-service` | `http://localhost:8081/swagger-ui.html` | `/v3/api-docs` (solo las tres consultas) |

Cada operacion documenta sus codigos de respuesta reales (en gym-crm, tambien los 502/503/504 del broker), el esquema de
seguridad Bearer (boton *Authorize*) y la cabecera `X-Transaction-Id`. Un test por servicio verifica el contrato.

## Pruebas

```bash
mvn clean verify     # TODO: unitarios + componente + integracion + regla de cobertura (>= 80 % de lineas), entre 10 y 17 min segun la maquina
mvn -pl gym-crm -am verify   # un solo modulo (con test-support, que necesita)
```

| Modulo | Tests | Cobertura de lineas |
|---|---|---|
| `gym-crm` | 871 (254 son escenarios Cucumber de componente) | 98,9 % |
| `trainer-workload-service` | 502 (165 son escenarios Cucumber de componente; 8 opcionales, contra un `mongod` real) | 99,3 % |
| `message-broker` | 23 | 100 % |
| `discovery-server` | 6 | 100 % |
| `test-support` | 40 (la libreria de pruebas que comparten los demas) | sin regla: no es codigo de produccion |
| `integration-tests` | 74 escenarios Cucumber de integracion | sin codigo de produccion |

### Tres niveles de prueba

| Nivel | Que prueba | Como | Donde |
|---|---|---|---|
| **Unitario / slice** | una clase o una capa | Mockito sin Spring, `@WebMvcTest`, `@DataMongoTest` | `src/test/java` de cada servicio |
| **De componente** (Cucumber) | **un servicio entero**, como caja negra, por HTTP real y por la cola | el servicio real (`@SpringBootTest` con puerto) y sus vecinos reemplazados por servidores reales dentro de la JVM del test: un broker ActiveMQ y un servidor MongoDB | `CucumberComponentTest` en `gym-crm` y en `trainer-workload-service`; los `.feature` en `src/test/resources/features` |
| **De integracion** (Cucumber) | **los servicios juntos**: gym-crm -> cola -> servicio de horas -> MongoDB | los **jars reales** de `message-broker`, `trainer-workload-service` y `gym-crm` como procesos aparte; solo MongoDB vive en la JVM del test | modulo `integration-tests` (`PlatformIT`) |

Los tests de integracion necesitan los jars ya empaquetados, por eso corren con Failsafe en la fase `verify` (con `mvn test`
no hacen nada, y asi el ciclo rapido no depende de ellos). Arrancan la plataforma completa una vez (unos 12 s) y los escenarios
la comparten: cada uno usa sus propios usuarios, y los que apagan algo (un servicio, el broker, la base) lo dejan encendido
al terminar. Toda la corrida tarda entre 4 y 10 minutos segun la maquina. Los logs de los tres procesos quedan en
`integration-tests/target/platform-logs`.

Los escenarios estan escritos en ingles (BDD: `Given / When / Then`), cada uno cuenta un caso de negocio, y los hay
**positivos, negativos y de borde**; los requisitos no funcionales (login y bloqueo por intentos fallidos, permisos,
tokens vencidos o falsificados, caidas y recuperacion, trazabilidad, que los logs no filtren secretos) tienen sus propios
escenarios.

### Elegir que tests correr (todos, o solo los de un endpoint)

Cada escenario lleva **etiquetas** de Cucumber y se elige con una expresion de etiquetas. El script `scripts/cucumber.sh`
arma el comando Maven que corresponde y corre **solo** Cucumber (los unitarios no corren):

```bash
scripts/cucumber.sh gym-crm                                   # todos los escenarios de componente de gym-crm
scripts/cucumber.sh gym-crm "@login"                          # todo el login
scripts/cucumber.sh gym-crm "@login and @brute-force"         # solo el bloqueo por intentos fallidos
scripts/cucumber.sh gym-crm "@add-training and @negative"     # POST /api/trainings, solo los casos de error
scripts/cucumber.sh workload "@get-workload-month"            # GET /api/trainer-workloads/{u}/years/{y}/months/{m}
scripts/cucumber.sh workload "@dead-letters"                  # mensajes invalidos que van a la cola de mensajes muertos
scripts/cucumber.sh integration "@resilience"                 # caidas y recuperaciones de la plataforma real
scripts/cucumber.sh all "@security"                           # la seguridad, en los tres juegos de tests
scripts/cucumber.sh gym-crm "@login" -Dcucumber.execution.dry-run=true   # solo comprueba que los pasos existan
```

En Windows se corre con Git Bash (`bash scripts/cucumber.sh ...`), igual que `scripts/verify-platform.sh`. Sin el script, es
el mismo filtro de Cucumber puesto a mano en Maven (las comillas son necesarias: la expresion lleva espacios):

```bash
mvn -B -pl gym-crm -am test -Dtest=CucumberComponentTest -Dsurefire.failIfNoSpecifiedTests=false -Dcucumber.filter.tags="@login and @brute-force"
```
```powershell
# PowerShell: el argumento entero entre comillas, porque PowerShell parte los -D...con.puntos
mvn -B -pl gym-crm -am test "-Dtest=CucumberComponentTest" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dcucumber.filter.tags=@login and @brute-force"
```

Se combinan con `and`, `or`, `not` y parentesis, por ejemplo `"@security and not @brute-force"`. Para un escenario puntual
se puede filtrar por nombre, con una expresion regular que tiene que coincidir con el nombre **completo** del escenario (por
eso los `.*` de los extremos): `scripts/cucumber.sh gym-crm "" "-Dcucumber.filter.name=.*Deleting a profile twice.*"` (una
sola frase; la barra `|` no funciona bien en el `cmd` de Windows). Los informes de cada corrida (HTML y JSON) quedan en `<modulo>/target/cucumber-reports`.

**Etiquetas comunes a los tres juegos de tests**

| Etiqueta | Que selecciona |
|---|---|
| `@positive`, `@negative`, `@edge` | el tipo de caso: el camino feliz, el que debe fallar con un error claro, y los limites (un minuto, 1440 minutos, fin de anio...) |
| `@security` | autenticacion, permisos, tokens (vencidos, mal firmados, de otro servicio), datos que no deben filtrarse |
| `@resilience` | que pasa cuando cae el broker, la base o un servicio, y como se recupera |
| `@observability` / `@logging` | ids de transaccion, niveles de log, que los logs no tengan secretos, health y metricas |
| `@nfr` | los requisitos no funcionales del feature (seguridad, resiliencia, observabilidad) |
| `@messaging`, `@dead-letters` | los avisos por la cola y los mensajes que no sirven |

**`gym-crm`, por endpoint**

| Etiqueta | Endpoint |
|---|---|
| `@registration` (`@trainee`, `@trainer`) | `POST /api/trainees`, `POST /api/trainers` |
| `@login` (`@brute-force`) | `POST /api/auth/login` |
| `@logout` | `POST /api/auth/logout` |
| `@password` | `PUT /api/auth/password` |
| `@activation` | `PATCH /api/trainees/{u}/status`, `PATCH /api/trainers/{u}/status` |
| `@get-trainee`, `@update-trainee`, `@delete-trainee` | `GET`, `PUT`, `DELETE /api/trainees/{u}` |
| `@get-trainer`, `@update-trainer` | `GET`, `PUT /api/trainers/{u}` |
| `@add-training` (`@boundary`) | `POST /api/trainings` |
| `@list-trainee-trainings`, `@list-trainer-trainings` | `GET /api/trainees/{u}/trainings`, `GET /api/trainers/{u}/trainings` |
| `@training-types` | `GET /api/training-types` |
| `@unassigned-trainers`, `@update-trainee-trainers` | `GET /api/trainees/{u}/unassigned-trainers`, `PUT /api/trainees/{u}/trainers` |
| `@permissions` | que cada endpoint solo conteste al duenio del perfil |
| `@trainee-profile`, `@trainer-profile`, `@trainings` | el archivo entero: todo lo de los perfiles de trainee, de trainer, o de los trainings |

**`trainer-workload-service`, por endpoint y por tipo de aviso**

| Etiqueta | Que selecciona |
|---|---|
| `@queries` (`@rest`) | todas las consultas HTTP juntas: las tres de abajo y los metodos que la API no ofrece |
| `@get-workload` | `GET /api/trainer-workloads/{u}` |
| `@get-workload-month` | `GET /api/trainer-workloads/{u}/years/{y}/months/{m}` |
| `@search-workload` | `GET /api/trainer-workloads?firstName=&lastName=` |
| `@not-offered` | los metodos que la API no ofrece (es de solo lectura) |
| `@workload-updates` | los avisos validos de la cola (ADD y DELETE, orden, repetidos) |
| `@concurrency`, `@slow` | avisos simultaneos del mismo trainer; el caso que agota los reintentos (el mas lento) |

**Integracion (`integration-tests`)**

| Etiqueta | Que selecciona |
|---|---|
| `@integration` | todos los escenarios de este juego (cada archivo lo lleva) |
| `@smoke` | un solo escenario, el camino mas corto: agendar un training y ver las horas (para comprobar que la plataforma arranca) |
| `@flow` | agendar trainings y ver las horas en el otro servicio |
| `@deletion` | borrar un trainee y que sus horas se descuenten |
| `@negative-flows` | lo que gym-crm rechaza no llega al servicio de horas |
| `@scaling` | dos copias del servicio de horas sobre la misma cola y la misma base |
| `@logging` | un mismo id de transaccion en los logs de los dos servicios; ningun secreto en los logs |

### Detalles de las pruebas unitarias y de integracion

- **MongoDB en los tests.** Los de integracion usan [mongo-java-server](https://github.com/bwaldvogel/mongo-java-server), un
  servidor que habla el protocolo real de Mongo y corre **dentro de la JVM del test** (`EmbeddedTestMongo`, en `test-support`): sin
  descargas ni Docker, rapido y repetible. Como es una reimplementacion (no construye los indices, no muestra planes), hay un
  grupo **opcional** de tests contra un `mongod` real: `RealMongoIntegrationTest` (indice con `explain()`, health UP, tipos
  BSON, concurrencia). Se activa con la variable `MONGODB_TEST_URI` y, sin ella, se omite:

```bash
MONGODB_TEST_URI=mongodb://localhost:27017 mvn -pl trainer-workload-service -am test -Dtest=RealMongoIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false
```
- **La mensajeria se prueba con un broker ActiveMQ REAL** (`EmbeddedTestBroker` en los tests de componente, con usuario y password
  y la misma politica de DLQ que `message-broker`; el jar real en los de integracion), no con mocks de JMS: permite publicar de
  verdad, leer lo que llego a la cola, hacer que el broker tarde, apagarlo o dejar que un mensaje agote sus reintentos y
  aparezca en la DLQ.
- **Puertos.** Los servidores de prueba que se apagan y se vuelven a encender en el mismo puerto (broker, MongoDB, los servicios
  de integracion) usan puertos entre 20000 y 29999 (`FreePort`), fuera del rango que el sistema operativo da a las conexiones
  salientes: en Windows, con un puerto "libre" del sistema, otra conexion podia quedarse con ese numero mientras el servidor
  estaba caido y el reinicio fallaba.
- **Esperas con condicion, nunca pausas fijas.** El consumo de la cola es asincronico: los pasos esperan (Awaitility, con tope) a
  que la cola quede vacia o a que aparezca el valor esperado.
- **Mutaciones.** Los cambios mas delicados se probaron rompiendolos a proposito y comprobando que algun test falla. En
  `Task_Testing`: en gym-crm, la guarda de acceso al propio perfil, la revocacion del token en el logout, el aviso al servicio
  de horas, un token escrito en el log y la regla de quien participa de un training; y en la integracion, la audiencia del JWT
  del servicio de horas, que un DELETE se aplique como ADD, que gym-crm no pase el id de transaccion en el mensaje, que se
  traguen los errores del broker y que el broker no pida autenticacion (15 escenarios fallaron, todos esperados). Antes
  (`Task_Messaging`): la politica de DLQ, `JMSXGroupID`, la clasificacion 503/504, el chequeo de mensajes repetidos y la
  sesion transaccional.
- **Defectos reales que encontraron los escenarios** (corregidos en produccion, con su test unitario): el motivo con que el
  servicio de horas manda un mensaje a la DLQ repetia los valores recibidos (podian ser datos sensibles), y un anio enorme en la
  URL de consulta daba 500 en vez de 400.
- **Concurrencia:** varios avisos simultaneos del mismo trainer (nuevo o existente, con ADD y DELETE mezclados) no pierden
  minutos (`@Version` + reintento desde la lectura); el mismo mensaje entregado a 6 hilos a la vez se aplica una sola vez.
- **Base caida:** el servicio responde 503 con `Retry-After`, sin filtrar nada, y se recupera solo cuando la base vuelve.
- **Independencia (FIRST):** cada test usa datos propios (usernames unicos, una base Mongo de nombre unico por contexto, un
  broker en un puerto libre). Ningun escenario depende de otro: cada uno se puede correr solo o en cualquier subconjunto (el
  motor de Cucumber para JUnit no mezcla el orden, asi que se comprobo partiendo cada juego en dos mitades complementarias,
  por ejemplo `@negative` y `not @negative`, y corriendolas por separado).
- **De punta a punta, con un `mongod` real:** `scripts/verify-platform.sh` (ver arriba).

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
- **MongoDB standalone, sin transacciones entre documentos.** Todo lo que tiene que ser atomico vive en UN documento (las
  horas y la marca del mensaje aplicado). Si se pasa a un replica set (recomendado en prod, ver `MONGODB_URI`), el modelo
  sigue valiendo tal cual. No hay replica set en el repo ni en los tests.
- **La idempotencia recuerda los ultimos 50 mensajes por trainer** (`processedMessageIds`), no todos. Es suficiente porque los
  avisos de un trainer se procesan de a uno y en orden, y una reentrega solo puede ser de los ultimos; no cubriria un mensaje
  reentregado despues de que pasaron mas de 50 posteriores del mismo trainer (el broker no reentrega mensajes viejos ya
  confirmados).
- **El esquema lo valida la aplicacion, no la base.** MongoDB acepta cualquier documento: la validacion (Bean Validation sobre
  el documento antes de guardar, mas las reglas del agregado) esta en el servicio. Un cliente que escriba directo en la
  coleccion se salta esas reglas; no hay `$jsonSchema` en la coleccion.
- **Un documento por trainer, con todos sus anios y meses.** Crece con los anios de actividad del trainer (unos pocos
  elementos por anio): muy lejos del limite de 16 MB de un documento. La busqueda por nombre es **exacta** (distingue
  mayusculas); una busqueda parcial o sin distinguir mayusculas no aprovecharia el indice.
- **Los datos del trainer solo se actualizan cuando llega un aviso** (ver mas abajo), y quien cambie `MONGODB_URI` de base
  empieza sin historial: el microservicio no lo reconstruye desde gym-crm.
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
- **Explicaciones.** [`docs/explicacion-testing.html`](docs/explicacion-testing.html) explica `Task_Testing`: BDD y Cucumber, los
  tres niveles de prueba, como se eligen los tests desde la linea de comandos y que se encontro probando.
  [`docs/explicacion-nosql.html`](docs/explicacion-nosql.html) explica `Task_NoSQL`: primero que es NoSQL y
  los conceptos de MongoDB que se usaron, y despues como se reflejaron en el proyecto.
  [`docs/explicacion-mensajeria.html`](docs/explicacion-mensajeria.html) explica `Task_Messaging` paso a paso.
  [`docs/explicacion-microservicios.html`](docs/explicacion-microservicios.html) describe la integracion de
  `Task_Microservices` (HTTP + circuit breaker), que esta reemplazada por la de este README.

## Docker

`gym-crm` (el principal), `trainer-workload-service` (el de reporte) y `message-broker` tienen su `Dockerfile` (multi-stage, JRE 21,
usuario sin privilegios, healthcheck). Las imagenes corren **solas** con las integraciones apagadas (H2, sin cola ni Mongo), o
**juntas** con PostgreSQL, MongoDB y ActiveMQ en una red propia (`gym-net`):

```bash
docker build -f gym-crm/Dockerfile -t gym-crm:1.0 .      # idem trainer-workload-service y message-broker
cp .env.example .env                                     # completar los secretos
docker compose up -d                                     # gym-crm :8090, trainer-workload-service :8091
```

Guia completa, con los comandos de cada subtarea, como mirar los logs desde adentro de los contenedores y las trampas
conocidas: [`docs/DOCKER.md`](docs/DOCKER.md).

## Estructura del repositorio

```
pom.xml                      POM padre: versiones (Spring Cloud, jjwt, springdoc, mongo-java-server) y regla de cobertura
docker-compose.yml           la plataforma completa en contenedores (2 servicios + cola + PostgreSQL + MongoDB) en la red gym-net
docker/                      logback-container.xml (logs a consola y archivo, solo en las imagenes) y manual.sh (lo mismo sin compose)
*/Dockerfile                 gym-crm, trainer-workload-service y message-broker (contexto de build: la raiz del repo)
scripts/
  service-token.sh           fabrica un token de servicio para consultar el microservicio a mano
  verify-platform.sh         levanta mongod, el broker, gym-crm y 2 microservicios y verifica la plataforma completa
  cucumber.sh                corre solo los escenarios de Cucumber que se pidan, por etiquetas (ver "Pruebas")
  probe/QueueProbe.java      cliente JMS de prueba (publicar, leer la DLQ) para verify-platform.sh
  probe/MongoProbe.java      cliente MongoDB de prueba (indices, plan de ejecucion, documentos) para verify-platform.sh
message-broker/              ActiveMQ embebido: BrokerConfig (auth, KahaDB, DLQ por cola), BrokerProperties
discovery-server/            Eureka
trainer-workload-service/    domain (documento Mongo) / repository / service / controller (consulta) / dto / mapper / messaging / security / web.logging / config (Mongo, indices)
gym-crm/                     el servicio original + integration/workload (publicacion en la cola, notificador con compensacion)
test-support/                libreria SOLO para tests: cliente HTTP y de la API de gym-crm, broker y MongoDB en la JVM, sonda de colas, base de los mundos de escenario y pasos Cucumber comunes (HTTP, logs, mensajes muertos)
integration-tests/           tests de integracion con Cucumber: levantan los jars reales y prueban los servicios juntos (sin codigo de produccion)
```

Los `.feature` de componente estan en `gym-crm/src/test/resources/features` y `trainer-workload-service/src/test/resources/features`;
los de integracion, en `integration-tests/src/test/resources/features`.
