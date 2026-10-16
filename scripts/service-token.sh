#!/usr/bin/env bash
# Fabrica un token de servicio (JWT HS256) para probar trainer-workload-service a mano: con curl, o pegandolo en
# el boton "Authorize" de su Swagger UI (http://localhost:8081/swagger-ui.html).
#
#   SERVICE_JWT_SECRET=<el mismo secreto que usan los servicios> bash scripts/service-token.sh [scope] [minutos]
#
#   scope    workload:read (por defecto, para consultar) o workload:write (para registrar avisos);
#            varios, separados por espacio: "workload:read workload:write"
#   minutos  vigencia del token (por defecto 30). Un valor negativo fabrica un token ya vencido, util para probar 401.
#
# Es una herramienta de DESARROLLO: quien conoce el secreto puede fabricar tokens validos, por eso el secreto nunca
# esta en el repo. Solo necesita openssl y date (Git Bash, Linux o macOS).
set -euo pipefail

: "${SERVICE_JWT_SECRET:?Definir SERVICE_JWT_SECRET con el mismo valor que usan gym-crm y trainer-workload-service}"
scope="${1:-workload:read}"
minutes="${2:-30}"

b64url() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }

now=$(date +%s)
header=$(printf '{"alg":"HS256","typ":"JWT"}' | b64url)
payload=$(printf '{"iss":"gym-crm","sub":"manual","aud":"trainer-workload-service","scope":"%s","iat":%s,"exp":%s}' \
  "$scope" "$now" $((now + minutes * 60)) | b64url)
signature=$(printf '%s' "$header.$payload" | openssl dgst -sha256 -hmac "$SERVICE_JWT_SECRET" -binary | b64url)

printf '%s.%s.%s\n' "$header" "$payload" "$signature"
