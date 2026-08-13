# Design Notes

## Rate-limit semantics

Both limits use a fixed epoch-second window so each policy has an unambiguous wall-clock boundary. This is deliberately
not a rolling window or token bucket: the implementation and its acceptance criteria use the same time model.

Pong keeps its one-per-second state in an `AtomicReference`. The atomic update is safe under concurrent requests and
does not block the Netty event loop. A clock rollback is denied until wall-clock time catches up with the remembered
window.

Ping persists this versioned record under an exclusive operating-system file lock:

```text
v1,<epoch-second>,<used-permits>\n
```

Every JVM also shares a fair path-scoped `ReentrantLock` inside its own process. This serializes normal same-JVM
contenders before they ask the operating system for the same lock, reducing starvation and preventing normal
`OverlappingFileLockException`. Path aliases can bypass that path key, so overlap is still caught explicitly and fails
closed. `FileLock` coordinates independent JVMs. File access and synchronous reporting run on Reactor's bounded-elastic
scheduler, away from Netty event loops. Invalid state, I/O failure, lock overlap, or clock rollback fails closed and does
not call Pong.

The local FileLock design is intentionally restricted to processes or containers on one host and a local filesystem.
It should not be used on NFS. A production distributed deployment should move the policy to an API gateway or use an
atomic shared store such as Redis or Hazelcast.

## Reactive request flow

```mermaid
sequenceDiagram
    participant S as Ping scheduler
    participant L as Shared FileLock limiter
    participant P as Pong WebFlux API

    S->>L: tryAcquire on boundedElastic
    alt permit denied or limiter failed
        L-->>S: LOCAL_RATE_LIMITED or LOCAL_LIMITER_ERROR
    else permit granted
        L-->>S: permit plus epoch window
        S->>P: POST /api/v1/pong (no retry, 800 ms timeout)
        alt first request in Pong window
            P-->>S: 200 {"message":"World"}
        else Pong already served a request
            P-->>S: 429 Problem Detail + Retry-After
        end
    end
```

Only local file/reporting operations leave the reactive event-loop threads. HTTP processing remains non-blocking. The
client does not retry, because a retry would create an outbound request not represented by a newly acquired local permit.

## Failure policy

| Failure | Result | Calls Pong? |
|---|---|---:|
| Two shared permits already used | `LOCAL_RATE_LIMITED` | No |
| State corruption, I/O fault, or clock rollback | `LOCAL_LIMITER_ERROR` | No |
| Pong returns 429 | `PONG_THROTTLED` | Yes |
| Pong returns valid World | `PONG_RESPONDED` | Yes |
| Timeout, connection fault, unexpected status/body | `FAILED` | Yes |

## Kafka/PostgreSQL audit side path

Every completed Ping attempt is logged first with a UUID event ID. `AttemptReporter` then offers the matching versioned
event to a bounded, single-worker audit executor. The offer is constant-time: a full queue is recorded as `DROPPED`,
while serialization, broker metadata, acknowledgement, and error callbacks stay on the audit worker. Kafka client
timeouts are intentionally short and no audit exception escapes into scheduling or HTTP classification.

`audit-service` consumes the JSON contract, validates its schema version and required fields, and writes PostgreSQL with
`INSERT ... ON CONFLICT (event_id) DO NOTHING`. Flyway owns table creation. Consumer failures are retried twice with a
fixed backoff and then published to the versioned topic's `.DLT` topic.

The delivery contract is explicit:

- before a Kafka acknowledgement, per-instance Ping logs are the source of truth and the side-path event may be lost;
- after acknowledgement, Kafka consumption is at least once and PostgreSQL persistence is idempotent by event ID;
- this is not end-to-end exactly once; zero-loss capture would require an outbox or durable local spool;
- Ping containers have no Compose dependency on Kafka, PostgreSQL, or Audit, and a failure-drill script verifies that
  their outage cannot change the primary rate-limit behavior.

```mermaid
sequenceDiagram
    participant P as Ping result reporter
    participant Q as Bounded audit executor
    participant K as Kafka
    participant A as Audit service
    participant D as PostgreSQL
    P->>P: append instance log with event ID
    P->>Q: non-blocking offer
    alt queue full or broker unavailable
        Q-->>P: dropped/failed metric only
    else Kafka acknowledges
        Q->>K: keyed JSON event
        K->>A: at-least-once delivery
        A->>D: INSERT ... ON CONFLICT DO NOTHING
        alt consumer failure
            A->>K: retry twice, then .DLT
        end
    end
```

The 800 ms client timeout is below the one-second scheduling period. Requests use `concatMap`, so an instance never
overlaps its own scheduled attempts. `onBackpressureDrop` sits before `concatMap`: if an attempt unexpectedly outlives a
tick, the stale tick is dropped and logged instead of terminating the scheduler or replaying a later burst.

## Fixed-window boundary trade-off

Both services can legally allow traffic close to the end of one epoch second and again at the beginning of the next.
That is the standard boundary burst of a fixed window. It is intentional because the services define limits per epoch
second. A rolling window, token bucket, or GCRA would smooth boundaries but implement a different contract.

## File-lock progress and crash behavior

- The in-process lock is fair, so queued threads are served in arrival order as far as `ReentrantLock` can guarantee.
- OS FileLock fairness across JVMs is not guaranteed. That is acceptable for the service's safety invariant; production
  systems needing fairness should use a gateway or external atomic limiter.
- The state is tiny, written while the exclusive lock is held, and forced before release.
- A file created by the current caller is the only zero-length state that may be initialized. An already existing empty
  file fails closed, because it may be evidence that another process died after truncation. During simultaneous first
  startup, a JVM may observe the newly created file before its creator writes it and reject one attempt; that is a safe
  availability loss and cannot exceed 2 RPS. Production durability would require a journal/checksum with atomic rename
  or an external transactional store. Non-empty malformed state also fails closed.

## Contract and code organization

`service-contract` owns the shared API path, protocol messages, and DTOs. Service-specific reusable values are split
by responsibility under each service's `constant` package: configuration validation, limiter file format and errors,
client classifications, metrics, and log templates. This keeps domain services free of duplicated hardcoded protocol
strings without introducing an unrelated catch-all constants class.
