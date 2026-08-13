#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIRECTORY="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
source "${SCRIPT_DIRECTORY}/lib/demo-common.sh"

require_docker
mkdir -p "${LOG_DIRECTORY}"

for service in "${APPLICATION_SERVICES[@]}"; do
    compose logs --no-color --timestamps "${service}" >"${LOG_DIRECTORY}/${service}.log"
done
compose logs --no-color --timestamps >"${LOG_DIRECTORY}/compose.log"

echo "Logs exported to ${LOG_DIRECTORY}"
