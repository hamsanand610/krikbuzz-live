# Engineering decisions

| ID | Decision | Reason | Consequence |
| --- | --- | --- | --- |
| D01 | One repository and a modular Java monolith | One participant can review a contract and its callers in one change | Enforce feature boundaries to prevent tight coupling |
| D02 | PostgreSQL is authoritative | Reconnects and restarts require durable ordered history | Persist before publishing and plan a recovery mechanism |
| D03 | Use native WebSocket and a permanent match cursor | Preserve the official client protocol across simulation cycles | Separate cycle identity from delivery sequence |
| D04 | Keep commentary asynchronous behind an AI interface | Provider latency and quotas are unpredictable | Bound retries and surface unavailable results |
| D05 | Start with documentation and local configuration examples | Keep T01 reviewable and avoid premature dependencies | Initialise application folders only in T04 |
| D06 | Native PostgreSQL 17 and environment-based credentials | Local development can proceed without Docker | Validate the schema with JPA and manage changes through Flyway |
| D07 | Stateless public health GET and same-origin client | Test the web boundary without credentials | Deny other routes until authorised. Database readiness requires separate verification |
| D08 | Target Java 25 LTS for the backend runtime | The approved runtime-upgrade task supersedes the original Java 21 planning target | Compile for Java 25 and require JDK 25 in the setup script; the prior T04 Java 21 checks remain historical evidence |
| D09 | Pin PostgreSQL JDBC 42.7.12 | The resolved 42.7.10 had two high-severity advisories; the patched release removes both findings | Retain the explicit version until the managed Spring Boot version includes the fix |
| D10 | Load Mockito in the test JVM through Surefire | Java 25 warns about runtime attachment | Resolve the test-only agent from Maven dependencies and preserve other JVM arguments |
| D11 | One persistent cluster outside Git with a verified cold backup | The old location denied writes | Use the restored cluster only. Keep recovery copies offline and back up new work separately |
| D12 | Loopback services and local shutdown signals | Avoid public shutdown routes and process-wide termination | Verify ownership and request graceful shutdown in reverse order |
| D13 | T05 delivery ledger and derived scorecards | Avoid divergent stored totals | Replay only the current cycle for a snapshot. Keep ordered history for recovery |
| D14 | Database deadline and transactional claim | Multiple schedulers may contend | One durable writer per due slot. No backlog after downtime |
| D15 | Run a separate local JAR | Repackaging a running JAR can damage it | Check locks and wait for JVM exit before replacing the runtime copy |
| D16 | Single ordered PostgreSQL cursor per socket | Avoid replay and broadcast races | Bounded memory and isolated senders at the cost of per-client reads |
| D17 | Short-lived signed JWTs with PostgreSQL session allowlist | Immediate logout and role enforcement | One database lookup per authenticated request |
| D18 | Project current-cycle data from the snapshot plus ordered socket messages | Avoid reloading the ledger per ball | Keep 384 deliveries and reconcile at over boundaries and reconnects. Reject stale snapshots |

D01–D04 record approved design direction. Implementation and provider choices remain pending. Record any change with its task, evidence and trade-off.

## M1–M5 review

Lock the match row before checking the current cycle and over. Settle points synchronously in the same transaction as the closing ball. On startup, reconcile legacy pending and zero-run records against played overs. Chat uses a separate short transaction after moderation. Each socket prioritises delivery pages, sends at most one chat per empty page and reconnects on overflow.
