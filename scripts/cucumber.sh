#!/usr/bin/env bash
# Corre SOLO los escenarios de Cucumber que se pidan (los de un endpoint, los negativos, los de seguridad... o todos).
#
# Uso:  scripts/cucumber.sh <modulo> ["expresion de etiquetas"] [argumentos extra de Maven]
#
#   modulo        gym-crm      tests de componente de gym-crm
#                 workload     tests de componente de trainer-workload-service
#                 integration  tests de integracion (levanta los jars reales; los empaqueta antes)
#                 all          los tres, uno tras otro
#   etiquetas     expresion de etiquetas de Cucumber; sin ella corren TODOS los escenarios del modulo
#
# Ejemplos:
#   scripts/cucumber.sh gym-crm "@login"                          # todo el login
#   scripts/cucumber.sh gym-crm "@login and @brute-force"         # solo el bloqueo por intentos fallidos
#   scripts/cucumber.sh gym-crm "@add-training and @negative"     # POST /api/trainings, solo casos de error
#   scripts/cucumber.sh workload "@get-workload-month"            # GET .../years/{year}/months/{month}
#   scripts/cucumber.sh integration "@resilience"                 # caidas y recuperaciones de la plataforma
#   scripts/cucumber.sh all "@security"                           # la seguridad de los tres juegos de tests
#   scripts/cucumber.sh gym-crm "@login" -Dcucumber.execution.dry-run=true   # solo comprueba que los pasos existen
#
# Las etiquetas disponibles estan en el README (seccion "Pruebas"). Los informes quedan en <modulo>/target/cucumber-reports.
# Windows: correrlo con Git Bash (`bash scripts/cucumber.sh ...`), igual que scripts/verify-platform.sh.

set -euo pipefail

usage() {
    sed -n '2,22p' "$0" | sed 's/^# \{0,1\}//'
    exit 2
}

[ $# -ge 1 ] || usage
target="$1"
tags="${2:-}"
shift $(( $# >= 2 ? 2 : 1 ))

cd "$(dirname "$0")/.."

# Etiquetas vacias = sin filtro. Entre comillas: la expresion lleva espacios y parentesis.
tag_option=()
if [ -n "$tags" ]; then
    tag_option=("-Dcucumber.filter.tags=$tags")
fi

# Componente: un modulo y lo que necesita (-am = test-support), solo la clase que lanza Cucumber (los unitarios no corren).
component() {
    local module="$1"
    shift
    mvn -B -pl "$module" -am test -Dtest=CucumberComponentTest -Dsurefire.failIfNoSpecifiedTests=false \
        -Djacoco.skip=true ${tag_option[@]+"${tag_option[@]}"} "$@"
}

# Integracion: hacen falta los 3 jars (se empaquetan sin correr sus tests) y Failsafe corre PlatformIT en la fase verify.
integration() {
    mvn -B -pl message-broker,trainer-workload-service,gym-crm,integration-tests -am verify -Dtest=NoSuchTest \
        -Dsurefire.failIfNoSpecifiedTests=false -Djacoco.skip=true ${tag_option[@]+"${tag_option[@]}"} "$@"
}

case "$target" in
    gym-crm)     component gym-crm "$@" ;;
    workload)    component trainer-workload-service "$@" ;;
    integration) integration "$@" ;;
    all)
        "$0" gym-crm "$tags" "$@"
        "$0" workload "$tags" "$@"
        "$0" integration "$tags" "$@"
        ;;
    *) usage ;;
esac
