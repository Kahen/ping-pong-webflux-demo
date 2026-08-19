#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIRECTORY="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
source "${SCRIPT_DIRECTORY}/lib/demo-common.sh"

require_docker

verify_audit_persistence=true
if [[ "${1:-}" == "--skip-audit-persistence" ]]; then
    verify_audit_persistence=false
elif [[ -n "${1:-}" ]]; then
    echo "Usage: $0 [--skip-audit-persistence]" >&2
    exit 1
fi

if [[ -n "${VERIFY_START_WINDOW:-}" || -n "${VERIFY_END_WINDOW:-}" ]]; then
    if [[ ! "${VERIFY_START_WINDOW:-}" =~ ^[0-9]+$ \
            || ! "${VERIFY_END_WINDOW:-}" =~ ^[0-9]+$ \
            || "${VERIFY_START_WINDOW}" -gt "${VERIFY_END_WINDOW}" ]]; then
        echo "VERIFY_START_WINDOW and VERIFY_END_WINDOW must define a valid inclusive epoch-second range" >&2
        exit 1
    fi
fi

for service in "${APPLICATION_SERVICES[@]}"; do
    if [[ "${verify_audit_persistence}" == "false" && "${service}" == "audit" ]]; then
        continue
    fi
    if ! compose ps --services --status running | grep -Fxq "${service}"; then
        echo "Service is not running: ${service}" >&2
        exit 1
    fi
done

"${SCRIPT_DIRECTORY}/export-logs.sh" >/dev/null

for service in "${PING_SERVICES[@]}"; do
    if ! grep -Fq "event=ping_attempt" "${LOG_DIRECTORY}/${service}.log"; then
        echo "No Ping attempt records were exported for ${service}" >&2
        exit 1
    fi
done
if ! grep -Fq "event=pong_request" "${LOG_DIRECTORY}/pong.log"; then
    echo "No Pong request records were exported" >&2
    exit 1
fi

read -r observed_minimum observed_maximum < <(awk '
    /event=ping_attempt/ {
        for (field_number = 1; field_number <= NF; field_number++) {
            if ($field_number ~ /^window=/) {
                split($field_number, window_field, "=")
                window = window_field[2] + 0
                if (minimum == "" || window < minimum) minimum = window
                if (maximum == "" || window > maximum) maximum = window
            }
        }
    }
    END { print minimum, maximum }
' "${LOG_DIRECTORY}/ping-1.log" "${LOG_DIRECTORY}/ping-2.log" "${LOG_DIRECTORY}/ping-3.log")

audit_start_window="${VERIFY_START_WINDOW:-$((observed_minimum + 1))}"
audit_end_window="${VERIFY_END_WINDOW:-$((observed_maximum - 1))}"
audit_count=0
if [[ "${verify_audit_persistence}" == "true" ]]; then
    expected_audit_count=$(( (audit_end_window - audit_start_window + 1) * ${#PING_SERVICES[@]} ))
    for poll_attempt in {1..20}; do
        audit_count="$(compose exec -T postgres psql -U ping_pong -d ping_pong -Atc \
            "SELECT COUNT(*) FROM ping_attempt_audit WHERE rate_limit_window BETWEEN ${audit_start_window} AND ${audit_end_window}" \
            | tr -d '[:space:]')"
        if [[ "${audit_count}" == "${expected_audit_count}" ]]; then
            break
        fi
        sleep 1
    done
    if [[ "${audit_count}" != "${expected_audit_count}" ]]; then
        echo "Expected ${expected_audit_count} audit events for windows ${audit_start_window}-${audit_end_window}, found ${audit_count}" >&2
        exit 1
    fi

    duplicate_count="$(compose exec -T postgres psql -U ping_pong -d ping_pong -Atc \
        "SELECT COUNT(*) FROM (SELECT event_id FROM ping_attempt_audit WHERE rate_limit_window BETWEEN ${audit_start_window} AND ${audit_end_window} GROUP BY event_id HAVING COUNT(*) > 1) duplicated" \
        | tr -d '[:space:]')"
    if [[ "${duplicate_count}" != "0" ]]; then
        echo "Duplicate Kafka event IDs were persisted: ${duplicate_count}" >&2
        exit 1
    fi
fi

awk -v configured_start="${VERIFY_START_WINDOW:-}" -v configured_end="${VERIFY_END_WINDOW:-}" \
    -v ping_one="${PING_SERVICES[0]}" -v ping_two="${PING_SERVICES[1]}" \
    -v ping_three="${PING_SERVICES[2]}" '
    /event=ping_attempt/ {
        window = ""
        outcome = ""
        instance = ""
        permit = ""
        outbound = ""
        for (field_number = 1; field_number <= NF; field_number++) {
            if ($field_number ~ /^window=/) {
                split($field_number, window_field, "=")
                window = window_field[2] + 0
            }
            if ($field_number ~ /^outcome=/) {
                split($field_number, outcome_field, "=")
                outcome = outcome_field[2]
            }
            if ($field_number ~ /^instance=/) {
                split($field_number, instance_field, "=")
                instance = instance_field[2]
            }
            if ($field_number ~ /^permit=/) {
                split($field_number, permit_field, "=")
                permit = permit_field[2]
            }
            if ($field_number ~ /^outbound=/) {
                split($field_number, outbound_field, "=")
                outbound = outbound_field[2]
            }
        }
        if (window == "" || outcome == "" || instance == "" || permit == "" || outbound == "") {
            next
        }
        attempts[window]++
        outcomes[window SUBSEP outcome]++
        instance_outcomes[window SUBSEP instance] = outcome
        instance_permits[window SUBSEP instance] = permit
        permits[window SUBSEP permit]++
        if (outbound == "true") outbound_attempts[window]++
        if (!(window in windows)) {
            windows[window] = 1
            if (minimum == "" || window < minimum) minimum = window
            if (maximum == "" || window > maximum) maximum = window
        }
    }
    /event=pong_request/ {
        pong_window = ""
        pong_outcome = ""
        for (field_number = 1; field_number <= NF; field_number++) {
            if ($field_number ~ /^window=/) {
                split($field_number, pong_window_field, "=")
                pong_window = pong_window_field[2] + 0
            }
            if ($field_number ~ /^outcome=/) {
                split($field_number, pong_outcome_field, "=")
                pong_outcome = pong_outcome_field[2]
            }
        }
        if (pong_window != "" && pong_outcome != "") {
            pong_requests[pong_window]++
            pong_outcomes[pong_window SUBSEP pong_outcome]++
        }
    }
    END {
        failed = 0
        stable_windows = 0
        first_window = configured_start == "" ? minimum + 1 : configured_start + 0
        last_window = configured_end == "" ? maximum - 1 : configured_end + 0
        for (window = first_window; window <= last_window; window++) {
            stable_windows++
            outbound = outbound_attempts[window] + 0
            responded = outcomes[window SUBSEP "PONG_RESPONDED"]
            throttled = outcomes[window SUBSEP "PONG_THROTTLED"]
            local_limited = outcomes[window SUBSEP "LOCAL_RATE_LIMITED"]
            pong_responded = pong_outcomes[window SUBSEP "RESPONDED"] + 0
            pong_throttled = pong_outcomes[window SUBSEP "THROTTLED"] + 0
            printf "window=%s | %s=%s[%s] %s=%s[%s] %s=%s[%s] | Ping outbound=%s | Pong received=%s (200=%s, 429=%s)\n", \
                    window, ping_one, instance_outcomes[window SUBSEP ping_one], instance_permits[window SUBSEP ping_one], \
                    ping_two, instance_outcomes[window SUBSEP ping_two], instance_permits[window SUBSEP ping_two], \
                    ping_three, instance_outcomes[window SUBSEP ping_three], instance_permits[window SUBSEP ping_three], \
                    outbound, pong_requests[window] + 0, pong_responded, pong_throttled
            if (attempts[window] != 3) {
                printf "window %s did not contain one attempt per Ping: %s attempts\n", window, attempts[window] > "/dev/stderr"
                failed = 1
            }
            if (instance_outcomes[window SUBSEP ping_one] == "" ||
                    instance_outcomes[window SUBSEP ping_two] == "" ||
                    instance_outcomes[window SUBSEP ping_three] == "") {
                printf "window %s did not contain all configured Ping instance IDs\n", window > "/dev/stderr"
                failed = 1
            }
            if (outbound != 2) {
                printf "window %s did not use exactly two global Ping permits: %s outbound attempts\n", window, outbound > "/dev/stderr"
                failed = 1
            }
            if (permits[window SUBSEP "1/2"] != 1 || permits[window SUBSEP "2/2"] != 2) {
                printf "window %s had unexpected permit allocation: permit_1_of_2=%s permit_2_of_2=%s\n", \
                        window, permits[window SUBSEP "1/2"] + 0, permits[window SUBSEP "2/2"] + 0 > "/dev/stderr"
                failed = 1
            }
            if (responded != 1 || throttled != 1 || local_limited != 1) {
                printf "window %s had unexpected outcomes: responded=%s throttled=%s local_limited=%s\n", window, responded, throttled, local_limited > "/dev/stderr"
                failed = 1
            }
            if (pong_requests[window] != 2 || pong_responded != 1 || pong_throttled != 1) {
                printf "window %s had unexpected Pong requests: received=%s responded=%s throttled=%s\n", \
                        window, pong_requests[window] + 0, pong_responded, pong_throttled > "/dev/stderr"
                failed = 1
            }
            for (key in outcomes) {
                split(key, parts, SUBSEP)
                if (parts[1] == window && outcomes[key] > 0) seen[parts[2]] = 1
            }
        }
        if (stable_windows < 3) {
            print "fewer than three complete windows were observed" > "/dev/stderr"
            failed = 1
        }
        required[1] = "PONG_RESPONDED"
        required[2] = "LOCAL_RATE_LIMITED"
        required[3] = "PONG_THROTTLED"
        for (required_number = 1; required_number <= 3; required_number++) {
            if (!(required[required_number] in seen)) {
                printf "required outcome was not observed: %s\n", required[required_number] > "/dev/stderr"
                failed = 1
            }
        }
        if ("LOCAL_LIMITER_ERROR" in seen) {
            print "local limiter error was observed" > "/dev/stderr"
            failed = 1
        }
        if ("FAILED" in seen) {
            print "failed Pong call was observed" > "/dev/stderr"
            failed = 1
        }
        if (!failed) {
            printf "verified %s complete windows: Ping and Pong logs agree in every window\n", stable_windows
        }
        exit failed
    }
' "${LOG_DIRECTORY}/ping-1.log" "${LOG_DIRECTORY}/ping-2.log" \
    "${LOG_DIRECTORY}/ping-3.log" "${LOG_DIRECTORY}/pong.log"

if [[ "${verify_audit_persistence}" == "true" ]]; then
    echo "verified Kafka audit persistence: ${audit_count} unique events in PostgreSQL"
fi
