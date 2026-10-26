#!/usr/bin/env bash
# Verifica la plataforma COMPLETA con procesos reales: levanta un MongoDB (mongod), el message-broker (ActiveMQ), el
# discovery-server, DOS instancias de trainer-workload-service y gym-crm (los jars empaquetados), los hace hablar por la
# cola y comprueba cada requisito de Task_NoSQL (documento e indices en un mongod REAL, busqueda por nombre, base
# compartida entre instancias, caida y vuelta de Mongo), de Task_Messaging y lo que sigue vigente de Task_Microservices.
# Cada chequeo imprime [OK] o [FALLA]; el codigo de salida es 0 solo si todos pasan. Dura unos 8-11 minutos.
#
#   mvn clean package -DskipTests        # una vez, para generar los jars
#   bash scripts/verify-platform.sh
#
# Usa puertos propios (28xxx, 28017 para Mongo y 61698) para no chocar con instancias que haya levantadas, y secretos
# descartables. El mongod que levanta es PROPIO del script (puerto 28017, datos en una carpeta temporal): no toca el
# servicio de MongoDB de la maquina. Requiere: JDK 21 (java y jar), curl y openssl (Git Bash, Linux o macOS) y MongoDB
# Community instalado (el script busca mongod en el PATH, en MONGOD_BIN o en C:/Program Files/MongoDB).
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK="${TMPDIR:-/tmp}/gym-platform-verify"
EUR_PORT=${EUREKA_PORT:-28761}
GYM_PORT=${GYMCRM_PORT:-28080}
W1_PORT=${WORKLOAD_PORT:-28081}
W2_PORT=$((W1_PORT + 1))
BRK_PORT=${BROKER_PORT:-61698}
MONGO_PORT=${MONGO_PORT:-28017}
EUR="http://localhost:$EUR_PORT"
GYM="http://localhost:$GYM_PORT"
W1="http://localhost:$W1_PORT"
W2="http://localhost:$W2_PORT"

JAR_BROKER="$ROOT/message-broker/target/message-broker-1.0-SNAPSHOT.jar"
JAR_EUREKA="$ROOT/discovery-server/target/discovery-server-1.0-SNAPSHOT.jar"
JAR_WORKLOAD="$ROOT/trainer-workload-service/target/trainer-workload-service-1.0-SNAPSHOT.jar"
JAR_GYM="$ROOT/gym-crm/target/gym-crm-1.0-SNAPSHOT.jar"
for jar in "$JAR_BROKER" "$JAR_EUREKA" "$JAR_WORKLOAD" "$JAR_GYM"; do
  [ -f "$jar" ] || { echo "Falta $jar: ejecutar primero  mvn clean package -DskipTests"; exit 2; }
done

# El ejecutable de MongoDB: MONGOD_BIN, el PATH o la carpeta de instalacion de Windows (la version mas nueva).
MONGOD="${MONGOD_BIN:-$(command -v mongod 2> /dev/null || ls -d /c/Program\ Files/MongoDB/Server/*/bin/mongod.exe 2> /dev/null | sort -V | tail -1)}"
[ -n "$MONGOD" ] && [ -x "$MONGOD" ] || { echo "No encuentro mongod: instalar MongoDB Community (winget install MongoDB.Server) o definir MONGOD_BIN"; exit 2; }

rm -rf "$WORK"; mkdir -p "$WORK/lib" "$WORK/libw" "$WORK/mongo-data"
cd "$WORK"   # el broker guarda sus mensajes en ./activemq-data, dentro de esta carpeta descartable
export BROKER_PASSWORD="$(openssl rand -base64 24)"
export SERVICE_JWT_SECRET="$(openssl rand -base64 48)"
# Tolerancia para la caida de Mongo de unos segundos de la seccion L (la politica de cada perfil es mas corta).
export GYMCRM_WORKLOAD_MESSAGING_REDELIVERY_MAXIMUM_REDELIVERIES=6
export BROKER_URL="tcp://localhost:$BRK_PORT"
MONGO_DB="gymcrm_workload_verify"
export MONGODB_URI="mongodb://localhost:$MONGO_PORT/$MONGO_DB"
export EUREKA_URL="$EUR/eureka/"
JSON=(-H 'Content-Type: application/json')
QUEUE="trainer-workload.updates"
DLQ="DLQ.trainer-workload.updates"

pass=0; fail=0; PIDS=()
check() { local desc=$1; shift; if "$@" > /dev/null 2>&1; then printf '  [OK]    %s\n' "$desc"; pass=$((pass + 1)); else printf '  [FALLA] %s\n' "$desc"; fail=$((fail + 1)); fi; }
section() { printf '\n== %s\n' "$1"; }
stop_pid() { local p=$1; if [ -r "/proc/$p/winpid" ]; then taskkill //F //T //PID "$(cat /proc/$p/winpid)" > /dev/null 2>&1; else kill "$p" 2> /dev/null; fi; }
trap 'for p in "${PIDS[@]}"; do stop_pid "$p"; done' EXIT

wait_up() { local i=0; until curl -sf "$1/actuator/health" | grep -q '"status":"UP"'; do i=$((i + 2)); [ "$i" -ge "$2" ] && return 1; sleep 2; done; }
wait_port() { local i; for i in $(seq 1 "${2:-30}"); do (echo > "/dev/tcp/localhost/$1") 2> /dev/null && return 0; sleep 1; done; return 1; }
eventually() { local n=$1 i; shift; for i in $(seq 1 "$n"); do "$@" && return 0; sleep 1; done; return 1; }
code() { curl -s -o /dev/null -w '%{http_code}' "$@"; }
field() { grep -oE "\"$1\":\"[^\"]+\"" | head -1 | cut -d'"' -f4; }
equals() { [ "$1" = "$2" ]; }
contains() { printf '%s' "$1" | grep -qF -- "$2"; }
not_contains() { ! printf '%s' "$1" | grep -qF -- "$2"; }
matches() { printf '%s' "$1" | grep -qE -- "$2"; }
is4xx() { [ "$1" -ge 400 ] && [ "$1" -lt 500 ]; }
lines_with() { grep -acF -- "$1" "$2"; }
mint() { bash "$ROOT/scripts/service-token.sh" "$@"; }

start_broker() { java -jar "$JAR_BROKER" --gymcrm.broker.port="$BRK_PORT" > "broker$1.log" 2>&1 & BROKER_PID=$!; PIDS+=($BROKER_PID); wait_port "$BRK_PORT" 40; }
# Las instancias del microservicio comparten UNA base MongoDB; WORKLOAD_LOG_LEVEL=DEBUG en una instancia la hace
# loguear tambien el nivel de operacion (ver la seccion G).
start_workload() { WORKLOAD_LOG_LEVEL="${3:-INFO}" java -jar "$JAR_WORKLOAD" --server.port="$1" > "workload$2.log" 2>&1 & LAST_PID=$!; PIDS+=($LAST_PID); }

# mongod PROPIO del script: puerto privado, datos en una carpeta temporal (sobreviven a reiniciarlo, como en un servidor real).
if command -v cygpath > /dev/null 2>&1; then MONGO_DATA="$(cygpath -w "$WORK/mongo-data")"; else MONGO_DATA="$WORK/mongo-data"; fi
start_mongo() { "$MONGOD" --port "$MONGO_PORT" --dbpath "$MONGO_DATA" --bind_ip 127.0.0.1 --logpath "$WORK/mongod$1.log" > /dev/null 2>&1 & MONGO_PID=$!; PIDS+=($MONGO_PID); wait_port "$MONGO_PORT" 40; }

# Cliente JMS de prueba (scripts/probe/QueueProbe.java): usa los jars de ActiveMQ que trae el jar del broker.
( cd "$WORK/lib" && jar xf "$JAR_BROKER" BOOT-INF/lib )
# Cliente MongoDB de prueba (scripts/probe/MongoProbe.java): usa los jars del driver que trae el jar del microservicio.
( cd "$WORK/libw" && jar xf "$JAR_WORKLOAD" BOOT-INF/lib )
if command -v cygpath > /dev/null 2>&1; then
  PROBE_CP="$(cygpath -w "$WORK/lib/BOOT-INF/lib")\\*"; PROBE_SRC="$(cygpath -w "$ROOT/scripts/probe/QueueProbe.java")"
  MPROBE_CP="$(cygpath -w "$WORK/libw/BOOT-INF/lib")\\*"; MPROBE_SRC="$(cygpath -w "$ROOT/scripts/probe/MongoProbe.java")"
else
  PROBE_CP="$WORK/lib/BOOT-INF/lib/*"; PROBE_SRC="$ROOT/scripts/probe/QueueProbe.java"
  MPROBE_CP="$WORK/libw/BOOT-INF/lib/*"; MPROBE_SRC="$ROOT/scripts/probe/MongoProbe.java"
fi
probe() { java -cp "$PROBE_CP" "$PROBE_SRC" "$1" "$BROKER_URL" gymcrm "$BROKER_PASSWORD" "${@:2}" 2>&1; }
publish_raw() { probe send "$QUEUE" "$1" "$2" | grep -c SENT; }                 # tipo cuerpo
drain() { probe drain "$1" | grep -E '^MSG|^DRAINED'; }                         # cola
mprobe() { java -cp "$MPROBE_CP" "$MPROBE_SRC" "$1" "mongodb://localhost:$MONGO_PORT" "$MONGO_DB" trainer_training_summaries "${@:2}" 2>&1 \
  | grep -a -E '^(INDEX|PLAN|DOC|COUNT|DROPPED)'; }

# Minutos de octubre de 2026 de un trainer. Las dos instancias leen la MISMA base, asi que alcanza con preguntarle a la
# primera que responda; un trainer sin avisos (404) son 0 minutos.
minutes() {
  local v base
  for base in "$W1" "$W2"; do
    v=$(curl -s -H "Authorization: Bearer $READ" "$base/api/trainer-workloads/$1/years/2026/months/10" | grep -oE '"trainingSummaryDuration":[0-9]+' | cut -d: -f2)
    [ -n "$v" ] && { echo "$v"; return; }
  done
  echo 0
}
minutes_is() { [ "$(minutes "$1")" = "$2" ]; }
READ=$(mint workload:read)

# ---------------------------------------------------------------------------------------------------------------
section "A. Arranque: MongoDB, broker, Eureka, 2 instancias del microservicio y gym-crm"
OUT=$(env -u BROKER_PASSWORD java -jar "$JAR_GYM" --server.port="$GYM_PORT" 2>&1 | grep -a -E "BROKER_PASSWORD" | head -1)
check "gym-crm sin BROKER_PASSWORD no arranca y nombra la variable" contains "$OUT" "BROKER_PASSWORD"
OUT=$(env -u BROKER_PASSWORD java -jar "$JAR_WORKLOAD" --server.port="$W1_PORT" 2>&1 | grep -a -E "BROKER_PASSWORD" | head -1)
check "el microservicio sin BROKER_PASSWORD no arranca y nombra la variable" contains "$OUT" "BROKER_PASSWORD"
OUT=$(env -u MONGODB_URI java -jar "$JAR_WORKLOAD" --spring.profiles.active=prod --server.port="$W1_PORT" 2>&1 | grep -a -E "MONGODB_URI" | head -1)
check "el microservicio en prod sin MONGODB_URI no arranca y nombra la variable" contains "$OUT" "MONGODB_URI"
check "y ese mensaje nunca incluye el password del broker" not_contains "$OUT" "$BROKER_PASSWORD"

check "mongod (propio del script) arranca" start_mongo 1
java -jar "$JAR_EUREKA" --server.port="$EUR_PORT" > eureka.log 2>&1 & PIDS+=($!)
start_workload "$W1_PORT" 1; WPID1=$LAST_PID
wait_port "$W1_PORT" 90
check "el microservicio arranca ANTES que el broker (API viva) y su health da 503 por el broker" test "$(code "$W1/actuator/health")" = 503
check "message-broker arranca" start_broker 1
check "el consumidor se conecta solo al aparecer el broker: health UP, sin reiniciar" wait_up "$W1" 60
start_workload "$W2_PORT" 2; WPID2=$LAST_PID
java -jar "$JAR_GYM" --server.port="$GYM_PORT" > gymcrm.log 2>&1 & GPID=$!; PIDS+=($GPID)
check "segunda instancia del microservicio arranca y queda UP" wait_up "$W2" 120
check "gym-crm arranca y queda UP (su health incluye al broker)" wait_up "$GYM" 150
registered() { local apps; apps=$(curl -s -H 'Accept: application/json' "$EUR/eureka/apps"); contains "$apps" '"app":"GYM-CRM"' && contains "$apps" '"app":"TRAINER-WORKLOAD-SERVICE"'; }
check "los dos servicios figuran registrados en Eureka (informativo: ya no se llaman por ahi)" eventually 60 registered

reg() { curl -s "${JSON[@]}" -X POST "$GYM/api/$1" -d "$2"; }
mk_trainer() { reg trainers "{\"firstName\":\"$1\",\"lastName\":\"Verif\",\"specialization\":\"YOGA\"}" | field username; }
new_trainee() { local t; t=$(reg trainees "{\"firstName\":\"$1\",\"lastName\":\"Verif\"}"); TEU=$(printf '%s' "$t" | field username); TET=$(printf '%s' "$t" | field token); }
add_training() { # trainer fecha minutos
  curl -s -D "$WORK/headers.txt" -o "$WORK/body.txt" -w '%{http_code}' "${JSON[@]}" -H "Authorization: Bearer $TET" -X POST "$GYM/api/trainings" \
    -d "{\"traineeUsername\":\"$TEU\",\"trainerUsername\":\"$1\",\"trainingName\":\"Sesion\",\"trainingDate\":\"$2\",\"trainingDuration\":$3}"
}
new_trainee Ana
T1=$(mk_trainer Tomas)

# ---------------------------------------------------------------------------------------------------------------
section "B. De gym-crm al microservicio, por la cola (asincronico)"
check "alta de trainee y de trainer por la API" test -n "$TEU" -a -n "$T1"
check "agregar un training (60 min, octubre) -> 200" equals "$(add_training "$T1" 2026-10-16 60)" 200
TX=$(grep -i '^x-transaction-id' "$WORK/headers.txt" | tr -d '\r' | awk '{print $2}')
check "agregar un training (45 min, octubre) -> 200" equals "$(add_training "$T1" 2026-10-20 45)" 200
check "agregar un training (30 min, noviembre) -> 200" equals "$(add_training "$T1" 2026-11-03 30)" 200
check "el microservicio suma octubre = 105 min (llega por la cola: puede tardar un instante)" eventually 30 minutes_is "$T1" 105
hours_of() { local b; for b in "$W1" "$W2"; do curl -s -H "Authorization: Bearer $READ" "$b/api/trainer-workloads/$T1"; done; }
check "el resumen del trainer suma noviembre = 30 min" contains "$(hours_of)" '"month":11,"trainingSummaryDuration":30'
month_of() { local b; for b in "$W1" "$W2"; do curl -s -H "Authorization: Bearer $READ" "$b/api/trainer-workloads/$T1/years/2026/months/$1"; done; }
check "un mes sin entrenamientos responde 0" contains "$(month_of 12)" '"trainingSummaryDuration":0'
check "el broker no tiene mensajes pendientes en la cola principal (se consumieron todos)" contains "$(drain "$QUEUE")" "DRAINED 0"

# ---------------------------------------------------------------------------------------------------------------
section "C. Escalado: dos instancias leen la misma cola y se reparten el trabajo"
TRAINERS=()
for n in 1 2 3 4 5 6; do TRAINERS+=("$(mk_trainer "Par$n")"); done
for t in "${TRAINERS[@]}"; do add_training "$t" 2026-10-16 60 > /dev/null; add_training "$t" 2026-10-17 30 > /dev/null; done
ALL=1; for t in "${TRAINERS[@]}"; do eventually 30 minutes_is "$t" 90 || ALL=0; done
check "los 6 trainers quedaron con 90 min (ninguna instancia perdio ni duplico avisos)" test "$ALL" = 1
N1=$(grep -a -c "Aviso recibido" workload1.log); N2=$(grep -a -c "Aviso recibido" workload2.log)
printf '      avisos procesados: instancia 1 = %s, instancia 2 = %s\n' "$N1" "$N2"
check "AMBAS instancias procesaron avisos" test "$N1" -gt 0 -a "$N2" -gt 0
same_instance() { # cada trainer lo atendio UNA sola instancia (grupos de mensajes)
  local t a b
  for t in "${TRAINERS[@]}"; do
    a=$(grep -a -c "Aviso recibido: ADD de $t " workload1.log); b=$(grep -a -c "Aviso recibido: ADD de $t " workload2.log)
    { [ "$a" = 0 ] || [ "$b" = 0 ]; } || return 1
  done
}
check "todos los avisos de un mismo trainer los proceso UNA sola instancia (JMSXGroupID)" same_instance
same_view() { # las dos instancias leen la MISMA base: ven exactamente lo mismo de cada trainer
  local t a b
  for t in "${TRAINERS[@]}"; do
    a=$(curl -s -H "Authorization: Bearer $READ" "$W1/api/trainer-workloads/$t"); b=$(curl -s -H "Authorization: Bearer $READ" "$W2/api/trainer-workloads/$t")
    [ "$a" = "$b" ] && contains "$a" '"trainingSummaryDuration":90' || return 1
  done
}
check "las dos instancias ven LOS MISMOS datos de cada trainer, aunque uno solo lo procese (base compartida: el escalado es real)" same_view

# ---------------------------------------------------------------------------------------------------------------
section "D. Orden y compensacion: borrar el trainee publica un DELETE por training"
check "DELETE del trainee (con 15 trainings) -> 200" equals "$(code -H "Authorization: Bearer $TET" -X DELETE "$GYM/api/trainees/$TEU")" 200
ALL=1; for t in "$T1" "${TRAINERS[@]}"; do eventually 30 minutes_is "$t" 0 || ALL=0; done
check "el DELETE se procesa despues de su ADD: todos los trainers vuelven a 0 min" test "$ALL" = 1

# ---------------------------------------------------------------------------------------------------------------
section "E. Mensajes invalidos van a la DLQ y nada se rompe"
check "publico un JSON roto" equals "$(publish_raw workloadUpdate '{"trainerUsername":"Roto", esto no es json')" 1
check "publico un aviso al que le falta la duracion" equals "$(publish_raw workloadUpdate '{"trainerUsername":"SinDuracion","trainerFirstName":"A","trainerLastName":"B","isActive":true,"trainingDate":"2026-10-16","actionType":"ADD"}')" 1
check "publico un mensaje sin tipo" equals "$(publish_raw - 'hola')" 1
check "publico un tipo con el nombre de una clase Java (no se instancia)" equals "$(publish_raw java.lang.Runtime '{}')" 1
sleep 4
OUT=$(drain "$DLQ")
printf '%s\n' "$OUT" | cut -c1-200 | sed 's/^/      /'
check "los 4 mensajes invalidos estan en $DLQ" contains "$OUT" "DRAINED 4"
check "cada uno trae su motivo (dlqReason)" test "$(printf '%s' "$OUT" | grep -c 'reason=No se pudo\|reason=Falta\|reason=El mensaje no trae\|reason=Tipo de mensaje')" -ge 4
check "el motivo del aviso incompleto nombra el campo que falta" contains "$OUT" "trainingDuration"
check "la cola principal quedo vacia (no los reintenta sin fin)" contains "$(drain "$QUEUE")" "DRAINED 0"
check "ninguno creo un trainer (SinDuracion)" equals "$(code -H "Authorization: Bearer $READ" "$W1/api/trainer-workloads/SinDuracion")" 404
check "el microservicio siguio sano" wait_up "$W1" 10

# ---------------------------------------------------------------------------------------------------------------
section "F. Seguridad de la API de consulta del microservicio (JWT de servicio)"
SUMMARY="$W1/api/trainer-workloads/$T1"
check "sin token -> 401" equals "$(code "$SUMMARY")" 401
check "token de lectura -> 200 o 404 (llega al controller)" bash -c "c=\$(curl -s -o /dev/null -w '%{http_code}' -H 'Authorization: Bearer $READ' '$SUMMARY'); [ \$c = 200 ] || [ \$c = 404 ]"
check "token valido con otro scope (workload:write ya no existe) -> 403" equals "$(code -H "Authorization: Bearer $(mint workload:write)" "$SUMMARY")" 403
check "token vencido -> 401" equals "$(code -H "Authorization: Bearer $(mint workload:read -10)" "$SUMMARY")" 401
check "token firmado con otro secreto -> 401" equals "$(code -H "Authorization: Bearer $(SERVICE_JWT_SECRET=otro-secreto-totalmente-distinto-0123456789 bash "$ROOT/scripts/service-token.sh")" "$SUMMARY")" 401
check "token en la URL (?access_token=) no se acepta -> 401" equals "$(code "$SUMMARY?access_token=$READ")" 401
check "la API ya no recibe avisos por HTTP: POST sin token -> 401" equals "$(code "${JSON[@]}" -X POST "$W1/api/trainer-workloads" -d '{}')" 401
check "y con token valido el POST no es un exito (4xx)" is4xx "$(code "${JSON[@]}" -X POST -H "Authorization: Bearer $READ" "$W1/api/trainer-workloads" -d '{}')"
check "health y Swagger son publicos" test "$(code "$W1/actuator/health")" = 200 -a "$(code -L "$W1/swagger-ui.html")" = 200
SEARCH="$W1/api/trainer-workloads"
NAME_QUERY="firstName=Tomas&lastName=Verif"
check "la busqueda por nombre y apellido sin token -> 401" equals "$(code "$SEARCH?$NAME_QUERY")" 401
check "la busqueda con un token de otro scope -> 403" equals "$(code -H "Authorization: Bearer $(mint workload:write)" "$SEARCH?$NAME_QUERY")" 403
check "la busqueda sin apellido -> 400" equals "$(code -H "Authorization: Bearer $READ" "$SEARCH?firstName=Tomas")" 400
check "la busqueda con el apellido vacio -> 400" equals "$(code -H "Authorization: Bearer $READ" "$SEARCH?firstName=Tomas&lastName=")" 400
check "la busqueda con token de lectura -> 200 y trae al trainer por su nombre y apellido" \
  contains "$(curl -s -H "Authorization: Bearer $READ" "$SEARCH?$NAME_QUERY")" "\"trainerUsername\":\"$T1\""
check "la busqueda sin coincidencias -> 200 con una lista vacia (no 404)" \
  equals "$(curl -s -H "Authorization: Bearer $READ" "$SEARCH?firstName=Nadie&lastName=Nada")" "[]"
check "el contrato OpenAPI del microservicio publica solo consultas (sin POST)" bash -c "! curl -s '$W1/v3/api-docs' | grep -q '\"post\"'"

# ---------------------------------------------------------------------------------------------------------------
section "G. Trazabilidad: un transactionId, los logs de los dos servicios"
new_trainee Luz        # el trainee anterior se borro en la seccion D
T2=$(mk_trainer Marta)
check "agregar un training -> 200" equals "$(add_training "$T2" 2026-12-01 50)" 200
TX=$(grep -i '^x-transaction-id' "$WORK/headers.txt" | tr -d '\r' | awk '{print $2}')
check "la respuesta de gym-crm trae X-Transaction-Id" test -n "$TX"
check "ese id aparece en 3 o mas lineas del log de gym-crm" test "$(lines_with "$TX" gymcrm.log)" -ge 3
both_logs_have_tx() { [ "$(( $(lines_with "$TX" workload1.log) + $(lines_with "$TX" workload2.log) ))" -ge 2 ]; }
check "y el MISMO id en 2 o mas lineas de los logs del microservicio (viaja como propiedad del mensaje)" eventually 20 both_logs_have_tx
transaction_line() { cat workload1.log workload2.log | grep -a -F "$TX" | grep -aq "Aviso procesado: resultado=APPLIED"; }
check "nivel de TRANSACCION: el log del microservicio trae 'Aviso procesado: resultado=APPLIED' con ese mismo id" eventually 20 transaction_line
check "el microservicio adopta el id que le mandan en una consulta" \
  contains "$(curl -s -D - -o /dev/null -H "Authorization: Bearer $READ" -H 'X-Transaction-Id: traza-manual-12345678' "$W1/api/trainer-workloads/$T2")" 'traza-manual-12345678'
check "un id con forma de ataque se reemplaza" \
  test "$(curl -s -D - -o /dev/null -H "Authorization: Bearer $READ" -H 'X-Transaction-Id: falso; HTTP GET /admin' "$W1/api/trainer-workloads/$T2" | grep -ci 'falso')" = 0
check "un error de gym-crm (400) lleva transactionId en el cuerpo" contains "$(curl -s "${JSON[@]}" -X POST "$GYM/api/trainees" -d '{}')" '"transactionId"'
check "un error del microservicio (404) lleva transactionId en el cuerpo" contains "$(curl -s -H "Authorization: Bearer $READ" "$W1/api/trainer-workloads/Nadie.Existe")" '"transactionId"'
check "un 400 de validacion del microservicio (mes 13) lleva transactionId en el cuerpo" contains "$(curl -s -H "Authorization: Bearer $READ" "$W1/api/trainer-workloads/$T2/years/2026/months/13")" '"transactionId"'

# ---------------------------------------------------------------------------------------------------------------
section "H. Errores: ninguna entrada del cliente termina en 500"
BIG=$(printf 'x%.0s' $(seq 1 3000))
check "JSON roto en gym-crm -> 400" equals "$(code "${JSON[@]}" -X POST "$GYM/api/trainees" -d '{"firstName":')" 400
check "texto mas largo que la columna (3000 caracteres) -> 400" equals "$(code "${JSON[@]}" -X POST "$GYM/api/trainees" -d "{\"firstName\":\"$BIG\",\"lastName\":\"B\"}")" 400
check "duracion de 1441 min (mas de un dia) -> 400" equals "$(add_training "$T2" 2026-12-02 1441)" 400
check "fecha imposible -> 400" equals "$(add_training "$T2" 2026-02-30 30)" 400
check "tipo de contenido incorrecto -> 415" equals "$(code -H 'Content-Type: text/plain' -X POST "$GYM/api/trainees" -d x)" 415
check "mes 13 en el microservicio -> 400" equals "$(code -H "Authorization: Bearer $READ" "$W1/api/trainer-workloads/$T2/years/2026/months/13")" 400
check "metodo no soportado en el microservicio -> 4xx, no 5xx" is4xx "$(code -X PUT -H "Authorization: Bearer $READ" "$W1/api/trainer-workloads")"

# ---------------------------------------------------------------------------------------------------------------
section "L. MongoDB REAL: documento, indices, plan de la busqueda, y caida y vuelta de la base"
IDX=$(mprobe indexes)
printf '%s\n' "$IDX" | sed 's/^/      /'
check "la coleccion tiene el indice del _id (el username)" contains "$IDX" "INDEX _id_ "
check "y el indice compuesto (firstName, lastName), en ese orden y no unico" \
  contains "$IDX" 'INDEX idx_trainer_first_last_name keys={"firstName": 1, "lastName": 1} unique=false'
PLAN=$(mprobe plan Tomas Verif); PLAN_LAST=$(mprobe plan-last-only Verif)
printf '      por nombre y apellido: %s\n      solo por apellido:     %s\n' "$PLAN" "$PLAN_LAST"
check "la busqueda por nombre y apellido USA el indice (plan ganador del explain: IXSCAN)" contains "$PLAN" "PLAN IXSCAN index=idx_trainer_first_last_name"
check "contraste: por apellido solo NO lo usa (COLLSCAN: el indice empieza por el nombre)" contains "$PLAN_LAST" "PLAN COLLSCAN"
check "la busqueda por username usa el indice del _id" contains "$(mprobe plan-id "$T2")" "PLAN IXSCAN index=_id_"
DOC=$(mprobe doc "$T2")
printf '      %s\n' "$(printf '%s' "$DOC" | cut -c1-260)"
check "el documento del trainer: _id = su username, y su estado es un boolean" contains "$DOC" "\"_id\": \"$T2\""
check "tiene el estado como boolean (status: true) y la duracion como numero" matches "$DOC" '"status": true.*"trainingSummaryDuration": [0-9]+'
check "los anios y los meses estan anidados (years > months) como pide el enunciado" matches "$DOC" '"years": \[\{"year": 2026, "months": \[\{"month": 12'
check "sin el campo _class de Spring Data" not_contains "$DOC" "_class"
check "un documento por trainer (8 trainers distintos hasta aca)" contains "$(mprobe count)" "COUNT 8"

# La base cae unos segundos con un aviso en vuelo.
stop_pid "$MONGO_PID"; sleep 2
check "con Mongo caido el health del microservicio da 503 (DOWN)" equals "$(code "$W1/actuator/health")" 503
check "con Mongo caido gym-crm SIGUE operando: el training se acepta (200) y el aviso espera en la cola" equals "$(add_training "$T2" 2026-12-05 25)" 200
check "con Mongo caido la API de consulta responde 503 (nunca 500)" equals "$(code -H "Authorization: Bearer $READ" "$W1/api/trainer-workloads/$T2")" 503
HDRS=$(curl -s -D - -o /dev/null -H "Authorization: Bearer $READ" "$W1/api/trainer-workloads/$T2" | tr -d '\r')
check "el 503 trae Retry-After" matches "$HDRS" '^[Rr]etry-[Aa]fter: 1'
check "y el X-Transaction-Id para seguir el error en los logs" matches "$HDRS" '^[Xx]-[Tt]ransaction-[Ii]d: .+'
check "mongod rearranca con los MISMOS datos en disco" start_mongo 2
check "el microservicio se recupera SOLO (health UP, sin reiniciarlo)" wait_up "$W1" 60
dec_is() { curl -s -H "Authorization: Bearer $READ" "$W1/api/trainer-workloads/$T2" | grep -qF "\"month\":12,\"trainingSummaryDuration\":$1"; }
check "el aviso que llego con Mongo caido se aplico al volver (reintento de la cola): diciembre = 50 + 25 = 75 min" eventually 60 dec_is 75
check "ninguno de esos reintentos termino en la DLQ" contains "$(drain "$DLQ")" "DRAINED 0"
check "los datos previos sobrevivieron al reinicio de Mongo: 8 trainers" contains "$(mprobe count)" "COUNT 8"

# ---------------------------------------------------------------------------------------------------------------
section "I. DESACOPLE: con el microservicio caido gym-crm sigue operando, y al volver se pone al dia"
stop_pid "$WPID1"; stop_pid "$WPID2"; sleep 3
check "con las 2 instancias caidas, agregar un training -> 200" equals "$(add_training "$T2" 2026-10-16 50)" 200
check "con las 2 instancias caidas, otro training -> 200" equals "$(add_training "$T2" 2026-10-18 40)" 200
start_workload "$W1_PORT" 3 DEBUG; WPID1=$LAST_PID
check "el microservicio vuelve" wait_up "$W1" 120
check "y procesa lo que se acumulo en la cola mientras estuvo caido (90 min)" eventually 40 minutes_is "$T2" 90
check "nivel de OPERACION: con WORKLOAD_LOG_LEVEL=DEBUG el microservicio loguea tambien cada paso (buscar, periodo, guardar)" bash -c "grep -aq 'Buscando el resumen del trainer' workload3.log && grep -aq 'min ->' workload3.log && grep -aq 'guardado (version' workload3.log"
check "y esas lineas de operacion llevan el transactionId" bash -c "grep -a 'Buscando el resumen del trainer' workload3.log | grep -aqE 'txId=[0-9a-zA-Z-]{8,}'"

# ---------------------------------------------------------------------------------------------------------------
section "J. El BROKER cae: gym-crm es estricto (503), y los avisos publicados antes sobreviven al reinicio"
stop_pid "$WPID1"; sleep 3
check "con el microservicio caido, publico un aviso (30 min) que queda en la cola, en disco" equals "$(add_training "$T2" 2026-10-19 30)" 200
stop_pid "$BROKER_PID"; sleep 3
C1=$(add_training "$T2" 2026-10-21 10)
printf '      primer intento con el broker caido -> HTTP %s\n' "$C1"
check "con el broker caido, agregar un training -> 503 (o 504 si la conexion abierta se corto en el envio)" bash -c "[ '$C1' = 503 ] || [ '$C1' = 504 ]"
check "el cuerpo dice que la operacion no se realizo" contains "$(cat "$WORK/body.txt")" 'La operacion no se realizo'
check "segundo intento -> 503 (el aviso seguro no salio)" equals "$(add_training "$T2" 2026-10-21 10)" 503
check "el training no se guardo (rollback)" test "$(curl -s -H "Authorization: Bearer $TET" "$GYM/api/trainees/$TEU/trainings" | grep -o '2026-10-21' | wc -l)" -eq 0
check "/actuator/health de gym-crm -> 503 con el broker caido" equals "$(code "$GYM/actuator/health")" 503
check "lo que no avisa al microservicio sigue funcionando (alta de un usuario)" equals "$(code "${JSON[@]}" -X POST "$GYM/api/trainees" -d '{"firstName":"Sin","lastName":"Aviso"}')" 201
check "message-broker rearranca con los mismos datos en disco" start_broker 2
back_to_normal() { [ "$(add_training "$T2" 2026-10-22 20)" = 200 ]; }
check "gym-crm se reconecta SOLO (sin reiniciarlo) y vuelve a publicar" eventually 30 back_to_normal
start_workload "$W1_PORT" 4; WPID1=$LAST_PID
check "el microservicio vuelve" wait_up "$W1" 120
# La base ahora es MongoDB y persiste: la instancia nueva ve los 90 min que sumo la anterior (con H2 en memoria se perdian).
check "y procesa el aviso que sobrevivio al reinicio del broker y el nuevo (90 + 30 + 20 = 140 min en octubre)" eventually 60 minutes_is "$T2" 140

# ---------------------------------------------------------------------------------------------------------------
section "K. Higiene de los logs"
all_logs() { cat "$WORK"/*.log 2> /dev/null; }
check "el password del broker no aparece en ningun log" test "$(all_logs | grep -acF -- "$BROKER_PASSWORD")" = 0
check "el secreto de servicio no aparece en ningun log" test "$(all_logs | grep -acF -- "$SERVICE_JWT_SECRET")" = 0
check "el token del usuario no aparece en el log de gym-crm" test "$(lines_with "$TET" gymcrm.log)" = 0
check "el token de lectura no aparece en los logs del microservicio" test "$(cat workload*.log | grep -acF -- "$READ")" = 0
check "la URI de Mongo (mongodb://...) no aparece en ningun log: solo se loguea el nombre de la base" test "$(cat workload*.log | grep -acF -- 'mongodb://')" = 0
check "el microservicio logueo que verifica los indices de la coleccion (nombre de la base, sin la URI)" bash -c "grep -aq 'Indice listo: idx_trainer_first_last_name' workload1.log"
dlq_logged_without_content() {
  [ "$(cat workload*.log | grep -a "cola de mensajes muertos" | grep -ac "Mensaje invalido")" -ge 4 ] &&
    ! cat workload*.log | grep -a "cola de mensajes muertos" | grep -q "Roto|SinDuracion"
}
check "los mensajes invalidos quedaron registrados como WARN, con el motivo y sin su contenido" dlq_logged_without_content

printf '\n============================================================\n'
printf ' RESULTADO: %d chequeos OK, %d con falla   (logs en %s)\n' "$pass" "$fail" "$WORK"
printf '============================================================\n'
[ "$fail" -eq 0 ]
