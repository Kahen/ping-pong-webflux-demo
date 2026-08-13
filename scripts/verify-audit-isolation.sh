#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIRECTORY="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
source "${SCRIPT_DIRECTORY}/lib/demo-common.sh"

require_docker

echo "Stopping audit-service, Kafka, and PostgreSQL to prove main-path isolation..."
compose stop audit kafka postgres

DEMO_WARMUP_SECONDS="${AUDIT_FAILURE_WARMUP_SECONDS:-2}" \
DEMO_OBSERVATION_SECONDS="${AUDIT_FAILURE_OBSERVATION_SECONDS:-5}" \
    "${SCRIPT_DIRECTORY}/observe-demo.sh" --skip-audit-persistence

for service in "${PING_SERVICES[@]}" pong; do
    if ! compose ps --services --status running | grep -Fxq "${service}"; then
        echo "Main-path service stopped during audit failure drill: ${service}" >&2
        exit 1
    fi
done

echo "verified audit failure isolation: Ping/Pong continued without Kafka or PostgreSQL"
