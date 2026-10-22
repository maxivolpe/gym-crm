#!/usr/bin/env bash
# Fabrica un token de servicio (JWT HS256) para CONSULTAR a mano trainer-workload-service: con curl, o pegandolo en
# el boton "Authorize" de su Swagger UI (http://localhost:8081/swagger-ui.html).
#
#   SERVICE_JWT_SECRET=<el mismo secreto que usa trainer-workload-service> bash scripts/service-token.sh [scope] [minutos]
#
#   scope    workload:read (por defecto): el unico permiso que existe, para las consultas GET. Cualquier otro scope sirve
#            solo para probar que el servicio lo rechaza con 403.
#   minutos  vigencia del token (por defecto 30). Un valor negativo fabrica un token ya vencido, util para probar 401.
#
# Desde Task_Messaging gym-crm ya no llama a este servicio por HTTP (le avisa por una cola de ActiveMQ), asi que ningun
# servicio fabrica estos tokens: esta herramienta es la forma de consultar. Es una herramienta de DESARROLLO: quien conoce
# el secreto puede fabricar tokens validos, por eso el secreto nunca esta en el repo. Solo necesita openssl y date
# (Git Bash, Linux o macOS).
set -euo pipefail

: "${SERVICE_JWT_SECRET:?Definir SERVICE_JWT_SECRET con el mismo valor que usa trainer-workload-service}"
scope="${1:-workload:read}"
minutes="${2:-30}"

b64url() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }

now=$(date +%s)
header=$(printf '{"alg":"HS256","typ":"JWT"}' | b64url)
payload=$(printf '{"iss":"gym-crm","sub":"manual","aud":"trainer-workload-service","scope":"%s","iat":%s,"exp":%s}' \
  "$scope" "$now" $((now + minutes * 60)) | b64url)
signature=$(printf '%s' "$header.$payload" | openssl dgst -sha256 -hmac "$SERVICE_JWT_SECRET" -binary | b64url)

printf '%s.%s.%s\n' "$header" "$payload" "$signature"
