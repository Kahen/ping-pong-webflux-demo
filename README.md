# Ping/Pong WebFlux Demo

A production-oriented Ping/Pong backend demonstration using Java 21, Spring Boot 4.1, Spring
WebFlux, Kafka, PostgreSQL, Flyway, Groovy 5, Spock 2.4, JaCoCo, Docker Compose, and GitHub Actions.

The repository proves two independent limits:

- all Ping JVMs combined send at most **2 requests per epoch second**;
- Pong successfully handles at most **1 request per epoch second**, returning HTTP 429 for the other permitted Ping
  request.

## Architecture

```mermaid
flowchart LR
    subgraph Host["One host / shared local filesystem"]
        P1["Ping JVM 1"]
        P2["Ping JVM 2"]
        P3["Ping JVM 3"]
        F[("Versioned state file + OS FileLock\nGlobal Ping limit: 2 RPS")]
        O["Pong WebFlux JVM\nThrottle: 1 RPS"]
        P1 <--> F
        P2 <--> F
        P3 <--> F
        P1 --> O
        P2 --> O
        P3 --> O
    end
    P1 -. "best-effort audit" .-> K[(Kafka)]
    P2 -. "best-effort audit" .-> K
    P3 -. "best-effort audit" .-> K
    K --> A["Audit service\nretry + DLT"]
    A --> D[(PostgreSQL)]
```

Kafka and PostgreSQL form an asynchronous audit side path. A bounded single-worker queue ensures broker backpressure
cannot delay FileLock acquisition, scheduling, or the Ping-to-Pong HTTP result. Per-instance logs remain the source of
truth before Kafka acknowledges a record; after acknowledgement, consumer retries and an event-ID primary key provide
at-least-once processing with idempotent persistence. This is deliberately not claimed as end-to-end exactly once.

The `service-contract` module centralizes API paths, request/response records, and protocol messages. Each service
uses domain-scoped constant packages for reusable errors, metric names, logging fields, and the FileLock state format.
See [the design notes](docs/design.md) for algorithms, delivery guarantees, and failure behavior.

## Modules

| Module | Purpose |
|---|---|
| `service-contract` | Shared API/audit contracts, protocol messages, and DTOs |
| `pong-service` | Reactive API and lock-free one-RPS throttling |
| `ping-service` | Scheduler, WebClient, FileLock limiter, logs, and bounded best-effort Kafka publisher |
| `audit-service` | Kafka consumer, retry/DLT policy, Flyway migrations, and idempotent PostgreSQL persistence |
| `acceptance-tests` | Black-box test that launches one Pong and three separate Ping JVMs |

## API

```http
POST /api/v1/pong
Content-Type: application/json

{"message":"Hello"}
```

Successful response:

```http
HTTP/1.1 200 OK
Content-Type: application/json

{"message":"World"}
```

An additional request in the same second receives HTTP 429, `Retry-After: 1`, and an RFC 9457 Problem Detail. An
empty request or a message other than exact-case `Hello` receives HTTP 400 and does not consume Pong's permit.

## Build and test

Prerequisite: JDK 21. The Maven Wrapper downloads Maven 3.9.11.

```bash
./mvnw -B clean verify
```

`verify` runs:

- Checkstyle over production Java;
- 132 Spock unit/component/acceptance iterations;
- JaCoCo with 100% line and branch gates for the core throttling/limiting/result-classification packages;
- at least 90% line and branch coverage for each service overall;
- a real-process Failsafe test with four distinct JVM PIDs, separate Ping file logs, and exact complete-window outcomes:
  three attempts, two outbound calls, one Pong success, one Pong 429, and one local denial.

Reports are written to each service's `target/site/jacoco` and `target/surefire-reports` directories, plus
`acceptance-tests/target/failsafe-reports`.

## Run executable JARs

Build the applications first:

```bash
./mvnw -B -pl ping-service,pong-service -am package -DskipTests
mkdir -p runtime/logs runtime/state
```

In separate terminals, start Pong and three Ping processes:

```bash
java -jar pong-service/target/pong-service.jar --server.port=8081
```

```bash
java -jar ping-service/target/ping-service.jar --server.port=8082 \
  --ping.instance-id=ping-1 --ping.pong-base-url=http://localhost:8081 \
  --ping.rate-limit.state-file="$(pwd)/runtime/state/rate-limit.state" \
  --logging.file.name="$(pwd)/runtime/logs/ping-1.log"
```

Repeat the Ping command with IDs `ping-2`/`ping-3`, ports `8083`/`8084`, and corresponding log filenames. All Ping
processes must point to the same absolute state file. Stop the processes with `Ctrl-C`.

The business logs are deliberately compact and start with the shared epoch-second window, so Ping and Pong records can
be compared directly:

```text
window=1786550000 event=ping_attempt instance=ping-2 outcome=PONG_THROTTLED permit=2/2 outbound=true http_status=429 response=none error=none event_id=6f4...
window=1786550000 event=pong_request outcome=THROTTLED http_status=429 request=Hello response=none
```

Possible outcomes are `PONG_RESPONDED`, `LOCAL_RATE_LIMITED`, `PONG_THROTTLED`, `FAILED`, and
`LOCAL_LIMITER_ERROR`.

## Run with Docker Compose

Prerequisite: Docker Engine with Compose v2.

```bash
./scripts/run-demo.sh
```

This builds non-root Java 21 runtime images and starts Pong, three independent Ping containers, Kafka in KRaft mode,
PostgreSQL, and the Audit service. Pong is exposed on 8081, Ping health on 8082-8084, Audit health on 8085, Kafka on
19092, and PostgreSQL on local-only `127.0.0.1:15432`. The scripts generate a private PostgreSQL password in the ignored
`runtime/compose.env` file. A one-shot initializer gives UID 10001 access to the shared FileLock volume. Ping only
depends on Pong and the volume initializer—not Kafka or PostgreSQL—so the infrastructure remains a true side path.

The script waits for health and verifies seven complete windows by default (at least three are required). Every window
must contain exactly three attempts, two outbound calls, one Pong success, one Pong 429, and one local denial. It also
cross-checks the two Pong request records against the Ping results, requires persisted audit rows, and proves that the
event-ID primary key prevents duplicates. The verifier prints one compact reconciliation line per complete window, for
example:

```text
window=1786550000 | ping-1=PONG_RESPONDED[1/2] ping-2=PONG_THROTTLED[2/2] ping-3=LOCAL_RATE_LIMITED[2/2] | Ping outbound=2 | Pong received=2 (200=1, 429=1)
```

Useful commands:

```bash
./scripts/verify-demo.sh
./scripts/observe-demo.sh
./scripts/verify-audit-isolation.sh
./scripts/export-logs.sh
./scripts/stop-demo.sh
```

`verify-audit-isolation.sh` stops Kafka, PostgreSQL, and Audit, then rechecks the rate-limit invariants to prove an audit
outage cannot stop Ping/Pong. Query persisted evidence with:

```bash
./scripts/compose.sh exec -T postgres psql -U ping_pong -d ping_pong \
  -c 'SELECT instance_id, outcome, COUNT(*) FROM ping_attempt_audit GROUP BY instance_id, outcome;'
```

Exported per-service and combined logs remain under `runtime/logs`. `stop-demo.sh` removes containers and all demo
volumes, but preserves exported logs.

## Health and metrics

The application services expose `/actuator/health`. Metrics are available through `/actuator/metrics`:

- `ping.attempts` tagged by attempt outcome;
- `ping.audit.events` tagged by enqueue/publish/drop/failure status;
- `pong.requests` tagged by `responded`, `throttled`, or `bad_request`.

## CI strategy

GitHub Actions uses two sequential jobs:

1. `./mvnw -B clean verify` produces fast, precise test and JaCoCo diagnostics and runs the real-JVM acceptance test.
2. Docker Compose builds all application images, verifies the live Kafka/PostgreSQL audit pipeline and rate invariants,
   then stops audit infrastructure and proves the main path still works.

Docker does not replace Maven testing. Coverage, Surefire/Failsafe reports, and container logs are uploaded even on
failure. Images are validated locally in CI and are not pushed to a registry.

## Scope and production evolution

Kafka/PostgreSQL add behavior with an explicit purpose: searchable, idempotent audit persistence without coupling the
broker or database to the primary rate-limit path. For distributed production limiting, replace FileLock with an atomic
external limiter or gateway policy. For zero-loss audit capture, add a transactional outbox or durable local spool; the
current bounded publisher intentionally favors primary-path availability. The FileLock named volume must stay on one
Docker host and must not be backed by NFS.

## Verification map

Start with the invariant, then show the code and generated proof:

1. `PingAttemptService` acquires from `FileLockRateLimiter` before `PongClient.sayHello()` can run.
2. `FileLockRateLimiter` combines a fair path-scoped JVM lock with an OS FileLock and forces state while locked.
3. `FixedWindowThrottler` atomically changes one immutable state record through `AtomicReference.getAndUpdate`.
4. `./mvnw -B clean verify` runs concurrency, HTTP contract, failure-path, and real four-JVM tests plus coverage gates.
5. `./scripts/run-demo.sh` proves the packaged, non-root container topology; logs remain under `runtime/logs`.
6. `./scripts/verify-audit-isolation.sh` demonstrates that Kafka/PostgreSQL failure cannot change the core result.
