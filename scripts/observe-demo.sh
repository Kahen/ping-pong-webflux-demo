#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIRECTORY="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
source "${SCRIPT_DIRECTORY}/lib/demo-common.sh"

require_docker

warmup_seconds="${DEMO_WARMUP_SECONDS:-3}"
observation_seconds="${DEMO_OBSERVATION_SECONDS:-7}"
if [[ ! "${warmup_seconds}" =~ ^[0-9]+$ || ! "${observation_seconds}" =~ ^[1-9][0-9]*$ ]]; then
    echo "DEMO_WARMUP_SECONDS must be non-negative and DEMO_OBSERVATION_SECONDS must be positive" >&2
    exit 1
fi

observation_start=$(( $(date +%s) + warmup_seconds ))
observation_end=$(( observation_start + observation_seconds - 1 ))
wait_seconds=$(( observation_end - $(date +%s) + 2 ))

echo "Warming up, then observing epoch-second windows ${observation_start}-${observation_end}..."
sleep "${wait_seconds}"

VERIFY_START_WINDOW="${observation_start}" \
VERIFY_END_WINDOW="${observation_end}" \
    "${SCRIPT_DIRECTORY}/verify-demo.sh" "$@"
