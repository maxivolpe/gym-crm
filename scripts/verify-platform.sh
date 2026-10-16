#!/usr/bin/env bash
# Verifica la plataforma COMPLETA con procesos reales: levanta discovery-server, trainer-workload-service y gym-crm
# (los jars empaquetados), los hace hablar por HTTP y comprueba cada requisito del enunciado. Cada chequeo imprime
# [OK] o [FALLA]; el codigo de salida es 0 solo si todos pasan. Dura unos 3-5 minutos.
#
#   mvn clean package -DskipTests        # una vez, para generar los jars
#   bash scripts/verify-platform.sh
#
# Usa puertos propios (28xxx) para no chocar con instancias que haya levantadas, y un secreto de servicio
# descartable. Requiere: java 21, curl y openssl (Git Bash, Linux o macOS).
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK="${TMPDIR:-/tmp}/gym-platform-verify"
EUR_PORT=${EUREKA_PORT:-28761}; WKL_PORT=${WORKLOAD_PORT:-28081}; GYM_PORT=${GYMCRM_PORT:-28080}
EUR="http://localhost:$EUR_PORT"; WKL="http://localhost:$WKL_PORT"; GYM="http://localhost:$GYM_PORT"

JAR_EUREKA="$ROOT/discovery-server/target/discovery-server-1.0-SNAPSHOT.jar"
JAR_WORKLOAD="$ROOT/trainer-workload-service/target/trainer-workload-service-1.0-SNAPSHOT.jar"
JAR_GYM="$ROOT/gym-crm/target/gym-crm-1.0-SNAPSHOT.jar"
for jar in "$JAR_EUREKA" "$JAR_WORKLOAD" "$JAR_GYM"; do
  [ -f "$jar" ] || { echo "Falta $jar: ejecutar primero  mvn clean package -DskipTests"; exit 2; }
done

rm -rf "$WORK"; mkdir -p "$WORK"
export SERVICE_JWT_SECRET="$(openssl rand -base64 48)"
export EUREKA_URL="$EUR/eureka/"
JSON=(-H 'Content-Type: application/json')

pass=0; fail=0; PIDS=()
check() { local desc=$1; shift; if "$@" > /dev/null 2>&1; then printf '  [OK]    %s\n' "$desc"; pass=$((pass + 1)); else printf '  [FALLA] %s\n' "$desc"; fail=$((fail + 1)); fi; }
section() { printf '\n== %s\n' "$1"; }

stop_pid() { local p=$1; if [ -r "/proc/$p/winpid" ]; then taskkill //F //T //PID "$(cat /proc/$p/winpid)" > /dev/null 2>&1; else kill "$p" 2> /dev/null; fi; }
trap 'for p in "${PIDS[@]}"; do stop_pid "$p"; done' EXIT
start() { local name=$1 jar=$2; shift 2; java -jar "$jar" "$@" > "$WORK/$name.log" 2>&1 & PIDS+=($!); LAST_PID=$!; }
wait_up() { local i=0; until curl -sf "$1/actuator/health" | grep -q UP; do i=$((i + 2)); [ "$i" -ge "$2" ] && return 1; sleep 2; done; }

mint() { bash "$ROOT/scripts/service-token.sh" "$@"; }
code() { curl -s -o /dev/null -w '%{http_code}' "$@"; }
field() { grep -oE "\"$1\":\"[^\"]+\"" | head -1 | cut -d'"' -f4; }
equals() { [ "$1" = "$2" ]; }
contains() { printf '%s' "$1" | grep -qF -- "$2"; }
lines_with() { grep -acF -- "$1" "$2"; }

# ---------------------------------------------------------------------------------------------------------------
section "A. Arranque: los 3 servicios y el registro en Eureka"
start eureka "$JAR_EUREKA" --server.port="$EUR_PORT"
check "discovery-server (Eureka) arranca" wait_up "$EUR" 90
start workload "$JAR_WORKLOAD" --server.port="$WKL_PORT"; PID_WORKLOAD=$LAST_PID
start gymcrm "$JAR_GYM" --server.port="$GYM_PORT" \
  --eureka.client.registry-fetch-interval-seconds=3 --spring.cloud.loadbalancer.cache.ttl=3s   # solo para acelerar la demo
check "trainer-workload-service arranca" wait_up "$WKL" 120
check "gym-crm arranca" wait_up "$GYM" 150
registered() { local apps; apps=$(curl -s -H 'Accept: application/json' "$EUR/eureka/apps"); contains "$apps" '"app":"GYM-CRM"' && contains "$apps" '"app":"TRAINER-WORKLOAD-SERVICE"'; }
ok=""; for _ in $(seq 1 30); do registered && ok=1 && break; sleep 2; done
check "los dos servicios figuran registrados en Eureka" test -n "$ok"

# ---------------------------------------------------------------------------------------------------------------
section "B. Agregar y borrar trainings: gym-crm avisa al microservicio (ADD / DELETE)"
TE=$(curl -s "${JSON[@]}" -X POST "$GYM/api/trainees" -d '{"firstName":"Ana","lastName":"Verif"}')
TR=$(curl -s "${JSON[@]}" -X POST "$GYM/api/trainers" -d '{"firstName":"Tomas","lastName":"Verif","specialization":"YOGA"}')
TEU=$(printf '%s' "$TE" | field username); TET=$(printf '%s' "$TE" | field token); TRU=$(printf '%s' "$TR" | field username)
check "alta de trainee y de trainer por la API" test -n "$TEU" -a -n "$TRU"
add_training() { curl -s -D "$WORK/headers.txt" -o "$WORK/body.txt" -w '%{http_code}' "${JSON[@]}" -H "Authorization: Bearer $TET" \
  -X POST "$GYM/api/trainings" -d "{\"traineeUsername\":\"$TEU\",\"trainerUsername\":\"$TRU\",\"trainingName\":\"Sesion\",\"trainingDate\":\"$1\",\"trainingDuration\":$2}"; }
# El primer aviso puede tardar mientras Eureka y el load balancer se enteran de la instancia: se reintenta hasta 90 s.
first=""; for _ in $(seq 1 45); do first=$(add_training 2026-10-16 60); [ "$first" = "200" ] && break; sleep 2; done
check "POST /api/trainings (60 min, oct) -> 200" equals "$first" 200
check "POST /api/trainings (45 min, oct) -> 200" equals "$(add_training 2026-10-20 45)" 200
check "POST /api/trainings (30 min, nov) -> 200" equals "$(add_training 2026-11-03 30)" 200
READ=$(mint workload:read)
hours() { curl -s -H "Authorization: Bearer $READ" "$WKL/api/trainer-workloads/$TRU"; }
check "el microservicio sumo octubre = 105 min" contains "$(hours)" '"month":10,"trainingSummaryDuration":105'
check "el microservicio sumo noviembre = 30 min" contains "$(hours)" '"month":11,"trainingSummaryDuration":30'
check "consulta de un mes puntual (octubre) = 105" contains "$(curl -s -H "Authorization: Bearer $READ" "$WKL/api/trainer-workloads/$TRU/years/2026/months/10")" '"trainingSummaryDuration":105'
check "un mes sin entrenamientos responde 0" contains "$(curl -s -H "Authorization: Bearer $READ" "$WKL/api/trainer-workloads/$TRU/years/2026/months/12")" '"trainingSummaryDuration":0'
check "borrar el trainee -> 200 (sus 3 trainings se borran en cascada)" equals "$(code -H "Authorization: Bearer $TET" -X DELETE "$GYM/api/trainees/$TEU")" 200
check "el microservicio desconto los 3 trainings (sin anios)" contains "$(hours)" '"years":[]'

# El trainee de la seccion B ya se borro: las secciones siguientes usan uno nuevo.
TE=$(curl -s "${JSON[@]}" -X POST "$GYM/api/trainees" -d '{"firstName":"Luz","lastName":"Verif"}')
TEU=$(printf '%s' "$TE" | field username); TET=$(printf '%s' "$TE" | field token)

# ---------------------------------------------------------------------------------------------------------------
section "C. Seguridad entre servicios (JWT Bearer)"
WRITE_BODY="{\"trainerUsername\":\"$TRU\",\"trainerFirstName\":\"Tomas\",\"trainerLastName\":\"Verif\",\"isActive\":true,\"trainingDate\":\"2026-10-16\",\"trainingDuration\":10,\"actionType\":\"ADD\"}"
post_workload() { code "${JSON[@]}" -X POST "$WKL/api/trainer-workloads" -d "$WRITE_BODY" "$@"; }
check "sin token -> 401" equals "$(post_workload)" 401
check "token de solo lectura en un POST -> 403" equals "$(post_workload -H "Authorization: Bearer $READ")" 403
check "token de solo escritura en un GET -> 403" equals "$(code -H "Authorization: Bearer $(mint workload:write)" "$WKL/api/trainer-workloads/$TRU")" 403
check "token con el scope correcto -> 200" equals "$(post_workload -H "Authorization: Bearer $(mint workload:write)")" 200
check "token vencido -> 401" equals "$(post_workload -H "Authorization: Bearer $(mint workload:write -10)")" 401
check "token firmado con otro secreto -> 401" equals "$(post_workload -H "Authorization: Bearer $(SERVICE_JWT_SECRET=otro-secreto-totalmente-distinto-0123456789 bash "$ROOT/scripts/service-token.sh" workload:write)")" 401
check "token de servicio en la URL (?access_token=) no se acepta -> 401" equals "$(code "$WKL/api/trainer-workloads/$TRU?access_token=$READ")" 401
check "health y Swagger son publicos" test "$(code "$WKL/actuator/health")" = 200 -a "$(code -L "$WKL/swagger-ui.html")" = 200

# ---------------------------------------------------------------------------------------------------------------
section "D. Trazabilidad: un transactionId, los logs de los dos servicios"
add_training 2026-12-01 50 > /dev/null
TX=$(grep -i '^x-transaction-id' "$WORK/headers.txt" | tr -d '\r' | awk '{print $2}')
check "la respuesta de gym-crm trae X-Transaction-Id" test -n "$TX"
check "ese id aparece en 3 o mas lineas del log de gym-crm" test "$(lines_with "$TX" "$WORK/gymcrm.log")" -ge 3
check "y el MISMO id en 2 o mas lineas del log del microservicio" test "$(lines_with "$TX" "$WORK/workload.log")" -ge 2
check "el microservicio adopta el id que le mandan (llamada directa)" \
  contains "$(curl -s -D - -o /dev/null -H "Authorization: Bearer $READ" -H 'X-Transaction-Id: traza-manual-12345678' "$WKL/api/trainer-workloads/$TRU")" 'traza-manual-12345678'
check "un id con forma de ataque se reemplaza" \
  test "$(curl -s -D - -o /dev/null -H "Authorization: Bearer $READ" -H 'X-Transaction-Id: falso; HTTP GET /admin' "$WKL/api/trainer-workloads/$TRU" | grep -ci 'falso')" = 0
check "un error de gym-crm (400) lleva transactionId en el cuerpo" contains "$(curl -s "${JSON[@]}" -X POST "$GYM/api/trainees" -d '{}')" '"transactionId"'
check "un error del microservicio (404) lleva transactionId en el cuerpo" contains "$(curl -s -H "Authorization: Bearer $READ" "$WKL/api/trainer-workloads/Nadie.Existe")" '"transactionId"'

# ---------------------------------------------------------------------------------------------------------------
section "E. Errores: ninguna entrada del cliente termina en 500"
BIG=$(printf 'x%.0s' $(seq 1 3000))
check "JSON roto -> 400" equals "$(code "${JSON[@]}" -X POST "$GYM/api/trainees" -d '{"firstName":')" 400
check "texto mas largo que la columna (3000 caracteres) -> 400" equals "$(code "${JSON[@]}" -X POST "$GYM/api/trainees" -d "{\"firstName\":\"$BIG\",\"lastName\":\"B\"}")" 400
check "duracion de 1441 min (mas de un dia) -> 400" equals "$(add_training 2026-12-02 1441)" 400
check "fecha imposible -> 400" equals "$(add_training 2026-02-30 30)" 400
check "tipo de contenido incorrecto -> 415" equals "$(code -H 'Content-Type: text/plain' -X POST "$GYM/api/trainees" -d x)" 415
check "metodo no soportado en el microservicio -> 405" equals "$(code -X PUT -H "Authorization: Bearer $READ" "$WKL/api/trainer-workloads")" 405
check "mes 13 en el microservicio -> 400" equals "$(code -H "Authorization: Bearer $READ" "$WKL/api/trainer-workloads/$TRU/years/2026/months/13")" 400

# ---------------------------------------------------------------------------------------------------------------
section "F. Resiliencia: el microservicio se cae (modo estricto + circuit breaker)"
TE2=$(curl -s "${JSON[@]}" -X POST "$GYM/api/trainees" -d '{"firstName":"Nora","lastName":"Verif"}')
TEU=$(printf '%s' "$TE2" | field username); TET=$(printf '%s' "$TE2" | field token)
stop_pid "$PID_WORKLOAD"; sleep 2
all503=1; for _ in 1 2 3 4 5 6; do [ "$(add_training 2026-12-05 40)" = "503" ] || all503=0; done
check "con el microservicio caido, gym-crm responde 503 (6 intentos)" test "$all503" = 1
check "el cuerpo del 503 dice que la operacion no se realizo" contains "$(cat "$WORK/body.txt")" 'La operacion no se realizo'
check "el training NO se guardo (rollback)" test "$(curl -s -H "Authorization: Bearer $TET" "$GYM/api/trainees/$TEU/trainings" | grep -o '"trainingName"' | wc -l)" -eq 0
check "el circuit breaker quedo ABIERTO (metrica en Prometheus)" contains "$(curl -s "$GYM/actuator/prometheus")" 'state="open"} 1.0'
start workload2 "$JAR_WORKLOAD" --server.port="$WKL_PORT"
check "el microservicio vuelve a arrancar" wait_up "$WKL" 120
recovered=""; for _ in $(seq 1 40); do [ "$(add_training 2026-12-05 40)" = "200" ] && recovered=1 && break; sleep 3; done
check "gym-crm se recupera solo cuando el circuito se prueba de nuevo" test -n "$recovered"
check "el log de gym-crm registra el ciclo del circuito (CLOSED a OPEN a HALF_OPEN)" \
  test "$(grep -ac "State transition from CLOSED to OPEN" "$WORK/gymcrm.log")" -ge 1 -a "$(grep -ac "State transition from OPEN to HALF_OPEN" "$WORK/gymcrm.log")" -ge 1

# ---------------------------------------------------------------------------------------------------------------
section "G. Higiene de los logs"
all_logs() { cat "$WORK"/*.log 2> /dev/null; }
check "el secreto de servicio no aparece en ningun log" test "$(all_logs | grep -acF -- "$SERVICE_JWT_SECRET")" = 0
check "el token del usuario no aparece en el log de gym-crm" test "$(lines_with "$TET" "$WORK/gymcrm.log")" = 0
check "el token de lectura no aparece en el log del microservicio" test "$(lines_with "$READ" "$WORK/workload.log")" = 0
check "ninguna linea ERROR en los logs" test "$(all_logs | grep -ac " ERROR ")" = 0

printf '\n============================================================\n'
printf ' RESULTADO: %d chequeos OK, %d con falla   (logs en %s)\n' "$pass" "$fail" "$WORK"
printf '============================================================\n'
[ "$fail" -eq 0 ]
