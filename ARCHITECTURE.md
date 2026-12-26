# Architecture

The current path is `frontend/src/app` → `features/health` → the same-origin API → `config/SecurityConfiguration` → `health/HealthController`. Shared API configuration and base styles live in `shared/api` and `styles`. The backend root is `com.krikbuzz.live`. Add feature packages with their first working code. The diagram below describes the planned application. One deployable Java application keeps scoring, persistence and access checks within a single transaction boundary where needed. Feature packages keep responsibilities separate.

## Request and event paths

```mermaid
flowchart TD
    UI["React client"] -->|REST| API["Spring MVC and Security"]
    UI -->|Subscribe with since| WS["Native WebSocket hub"]
    WS -->|Replay and live events| UI
    API --> Services["Feature services"]
    Clock["Demo simulator"] --> Score["Scoring service"]
    Services --> Score
    Services --> DB[("PostgreSQL")]
    Score -->|Commit delivery and score| DB
    DB -->|Read committed rows| Dispatch["Ordered dispatcher"]
    Dispatch --> WS
    Dispatch -->|Queue work| Worker["Commentary worker"]
    Worker --> Adapter["AI provider interface"]
    Services -->|Moderation and Q&A| Adapter
    Adapter --> LLM["Eligible LLM provider"]
    Worker -->|Store verified result| DB
```

After commit, the simulator offers each matching sender a wakeup. The sender reads the persistent log. An idle scan every two seconds also catches commits without a signal.

## Boundaries and state

- The client will group views by feature, use TanStack Query for server data and use a single ordered feed per subscription. Never authorise an action from client state.
- Under `com.krikbuzz.live`, group `auth` and `user`, `match`, `scoring` and `simulator`, `realtime`, `prediction` and `leaderboard`, `chat` and `ai`. Keep shared configuration in `config` and narrowly reusable code in `common`. Services own rules. Repositories own database access.
- Spring Security reads Bearer tokens through JJWT. PostgreSQL V4 stores BCrypt credentials, role and independently revocable session IDs. The application checks both the signed role and the current account role on every authenticated request. Public sockets remain read-only. The admin simulation request competes for the same due slot as the timer.
- DemoSimulator polls PostgreSQL every 100 ms. Flyway V3 stores the next deadline on the match. A due row is locked with FOR UPDATE SKIP LOCKED. Only one transaction advances the 2500 ms deadline, draws a legal outcome for the current state and commits it with the cursor. A delay over 250 ms resets the schedule to avoid catch-up bursts. A failed transaction leaves the slot available.
- DemoOutcomes samples weighted events, respecting free hits and winning runs. MatchLedger reconstructs the cycle from history and starts the next on the following tick. Only after commit does Spring publish CommittedDelivery. This notification is transient. Consumers must recover gaps from replay and queue slow work outside the scheduler.
- Chat moderation must finish before an approved message can be broadcast. Numerical answers come from database queries and deterministic calculations. Validate generated claims against those facts. Keep commentary on a bounded asynchronous path with timeouts and limited retries. Expose unavailable results honestly.

## Proposed relationships

```mermaid
erDiagram
    MATCH ||--o{ CYCLE : repeats
    CYCLE ||--o{ INNINGS : contains
    INNINGS ||--o{ DELIVERY : records
    DELIVERY ||--o| COMMENTARY : receives
    INNINGS ||--o{ PREDICTION : scopes
    FAN ||--o{ PREDICTION : submits
    MATCH ||--o{ MESSAGE : groups
    FAN ||--o{ MESSAGE : writes
```

A delivery belongs to one innings and must be unique by permanent match and sequence. Scope an over to its cycle and innings so repeated over numbers cannot collide. Enforce one prediction per fan per scoped over. Keep scoring awards idempotent. Derive rankings from settled awards. Retention and future module schemas remain open.

## Replay during concurrent writes

```mermaid
sequenceDiagram
    participant C as Client
    participant H as Match hub
    participant D as PostgreSQL
    C->>H: Subscribe with last applied sequence S
    H->>D: Validate S against committed watermark H
    H->>H: Register one serial sender
    D-->>H: Ordered rows after S through H
    H-->>C: Replay in sequence order
    H-->>C: Ready at H
    H->>D: Continue reading after the last sent sequence
    H-->>C: Continue on the same serial sender
```

The watermark labels recovery. The sender always follows the same durable cursor, including commits between handshake and registration. It rebuilds the cursor cycle privately, then sends only higher sequences in pages of 32. Each virtual thread releases its database connection before network writes. The bounded queue holds one wakeup per fan. Coalescing signals preserves deliveries because the next query reads every intervening row. A fresh cycle resets the score projection while the cursor continues.

The TypeScript matchStream service advances only after the synchronous consumer applies a ball. A gap or application error reconnects at the previous cursor. The service ignores duplicates, retries with jitter up to 30 seconds, and reports recovered runs, wickets and delivery count. Persist the cursor together with the rendered snapshot if restoring across page loads.

## T05 scoring

MatchController reads repeatable snapshots from MatchLedger. A writer locks one match row, checks the event UUID and expected cursor, reconstructs the latest cycle with Score, validates the Outcome and commits the ball and cursor together. A retry with matching content returns its original sequence. Conflicting content or stale writes fail. After a result the next new ball starts another cycle with the same XIs. Statistics and wickets are SQL views. Replay uses the match and sequence primary key. Current score reconstruction uses the match, cycle and sequence index.

The demo follows MCC Laws 13, 16-19, 21-23, 32, 33 and 36 and ICC T20I condition 21.19 for free hits. Six legal balls form an over. Odd completed runs and over ends switch strike. Wides and no-balls add one penalty and do not consume a legal ball. Only wides are excluded from balls faced. Byes and leg-byes are excluded from bowler runs. Four additional runs denote a boundary. A winning penalty ends play immediately. A free hit carries over illegal balls. Bowled, caught and LBW are supported on ordinary legal dots. Run-outs, other dismissals, rain adjustments and tie-breakers are outside this model. Ten wickets or 120 legal balls end a demo innings. The chase also ends on reaching the first total plus one. XI positions 11 through 7 bowl in rotation.

## Trade-offs and failures

A single process reduces operational cost but shares memory, CPU and failure domains. At 100,000 fans, socket buffers, slow consumers, bandwidth and reconnect bursts are likely pressure points. Measure before naming a first bottleneck. On database failure, avoid publishing an uncommitted score. On provider failure, preserve score delivery and keep unmoderated chat private.

- **Multi-instance scaling (G1)**: `docker-compose.prod.yml` runs two backend replicas (`backend-1`, `backend-2`) behind `nginx` (`least_conn` + WebSocket upgrade), sharing PostgreSQL 17, `redis:7.4-alpine` (`krikbuzz:events` Pub/Sub + atomic Lua `DistributedRateLimiter`), and `llama.cpp` on an internal-only network. PostgreSQL `FOR UPDATE SKIP LOCKED` prevents duplicate simulation, commentary repair, innings summary recovery, and push retries; single-instance mode (`REDIS_ENABLED=false`) remains supported.
