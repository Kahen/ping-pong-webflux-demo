#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIRECTORY="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
source "${SCRIPT_DIRECTORY}/lib/demo-common.sh"

require_docker

if [[ -n "$(compose ps --quiet)" ]]; then
    "${SCRIPT_DIRECTORY}/export-logs.sh" || true
fi

compose down --volumes --remove-orphans
echo "Containers and demo volumes were removed. Exported logs remain in ${LOG_DIRECTORY}."
