#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIRECTORY="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
source "${SCRIPT_DIRECTORY}/lib/demo-common.sh"

require_docker

compose config --quiet
compose up --detach --build --wait --wait-timeout 180

echo "Services are healthy."
"${SCRIPT_DIRECTORY}/observe-demo.sh"

echo "Demo is running. Pong: 8081; Ping health: 8082-8084; Audit health: 8085."
echo "Kafka: localhost:19092; PostgreSQL: localhost:15432."
echo "Run ./scripts/stop-demo.sh when finished."
