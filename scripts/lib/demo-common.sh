#!/usr/bin/env bash

DEMO_LIBRARY_DIRECTORY="$(CDPATH= cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIRECTORY="$(CDPATH= cd -- "${DEMO_LIBRARY_DIRECTORY}/../.." && pwd)"
LOG_DIRECTORY="${PROJECT_DIRECTORY}/runtime/logs"
COMPOSE_ENV_FILE="${PROJECT_DIRECTORY}/runtime/compose.env"
PING_SERVICES=(ping-1 ping-2 ping-3)
APPLICATION_SERVICES=(pong audit "${PING_SERVICES[@]}")

cd "${PROJECT_DIRECTORY}"

require_command() {
    local command_name="$1"
    if ! command -v "${command_name}" >/dev/null 2>&1; then
        echo "Required command is not available: ${command_name}" >&2
        exit 1
    fi
}

require_docker() {
    require_command docker
    docker compose version >/dev/null
    docker info >/dev/null
}

ensure_compose_environment() {
    if [[ -s "${COMPOSE_ENV_FILE}" ]]; then
        return
    fi

    require_command openssl
    mkdir -p "$(dirname -- "${COMPOSE_ENV_FILE}")"
    local generated_password
    generated_password="$(openssl rand -hex 24)"
    (umask 077; printf 'POSTGRES_PASSWORD=%s\n' "${generated_password}" >"${COMPOSE_ENV_FILE}")
}

compose() {
    ensure_compose_environment
    docker compose --env-file "${COMPOSE_ENV_FILE}" "$@"
}
