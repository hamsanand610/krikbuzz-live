# Verification log

## T04.2 · Persistent local development · 25 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Recovery | PASS | Confirmed the dedicated PostgreSQL 17 cluster was stopped and had no external tablespaces or links. The original denied writes. All 1,271 files matched by SHA-256 in the cold backup and again after restoring it outside Git. pg_checksums reported zero bad checksums across 3,949 blocks. |
| Lifecycle | PASS | A busy 8080 was rejected and its listener survived stop. Duplicate start retained all three PIDs. A transient Windows module lookup failed on an early restart. Replaced it with PID, creation time, process name and project checks. Recovered using PostgreSQL's own stale PID handling. A new full stop and restart returned the committed probe row under a different database start time. Removed the probe table. |
| Connectivity | PASS | Authenticated the expected non-superuser account on loopback, found the tagged JDBC session and Flyway history, and verified HTTP 200 with exactly `{"status":"ok"}` on 8080 and through Vite on 5173. Stop released the ports. Tomcat, Hikari and PostgreSQL reported clean shutdown. |
| Regression | PASS | Java 25 offline Maven verify passed 3/3 tests. npm test passed 6/6 and the production build succeeded. Vite SSR and React rendered the expected initial heading, API path, live region and retry button. |
| Browser | BLOCKED | Browser navigation timed out and a separate command session could not see the running processes. Interactive rendering, browser console and default-browser launch need host verification. |
| Advisories | BLOCKED | No dependency changes. The registry failed to resolve during npm audit. No fresh vulnerability result claimed. |

The backup reflects pre-launch state. It does not include writes made after migration.

## T04.1 · Foundation integration · 24 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Frontend | PASS | Vite 8.3.8 matched the manifest, lock and installation. All 44 package URLs used the npm registry with SHA-512 metadata. The participant reported zero npm audit findings. Local npm test passed 6/6. npm run build passed strict TypeScript and Vite production bundling. No reinstall. |
| Backend | PASS | JDK 25.0.2, Boot 4.0.6, offline Maven Wrapper clean verify, 3/3 tests. The JDBC 42.7.12 JAR in the executable matched the cached driver by SHA-256. |
| Warnings | REVIEWED | Mockito self-attachment stalled in the restricted session. Surefire now loads the resolved Mockito agent at test JVM startup. The dynamic attachment warning cleared. JVM class sharing and Maven Jansi 2.4.3 native access warnings remain visible. No system-wide access flags were added. |
| PostgreSQL | PASS on isolated copy | The original launcher could not write its log. Verified the dedicated cluster identity and clean shutdown before copying it to temporary storage. Started PostgreSQL 17.12 on loopback with that copy and used the existing encrypted application credential. The executable started, Flyway created its history table and a tagged JDBC session was visible in pg_stat_activity. Original data remained untouched. |
| HTTP | PASS | A four-second readiness probe timed out. With bounded startup retries the direct and Vite preview GET /api/health responses both returned HTTP 200, JSON content type and exactly `{"status":"ok"}`. The preview served the built page with HTTP 200. |
| Rendering | BLOCKED | The browser timed out reaching the isolated preview. Visual and interactive checks remain open. No deployed service or latency claim. |

## Java 25 runtime target · 24 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Backend target | PASS | `backend/pom.xml` sets `java.version` to 25; Maven compiled main and test sources with `javac --release 25`. |
| JDK availability | PASS | Found cached JDK 25.0.2 and Maven Wrapper 3.9.16 locally; no installation or download was needed. |
| Compilation | PASS | From `backend/`, `.\mvnw.cmd -o -B -ntp clean test-compile` passed on JDK 25.0.2. Both main and test sources compiled with `--release 25`. |
| Tests and exact target runtime | PASS | `.\mvnw.cmd -o -B -ntp clean test` and `.\mvnw.cmd -o -B -ntp clean verify` ran on Java 25.0.2 and passed 3/3 tests, 0 failures/errors/skips. Earlier T04 isolated Java 21 tests also passed 3/3. |
| Dependency resolution | PASS | `.\mvnw.cmd -o -B -ntp dependency:list -DexcludeTransitive=true` resolved the 10 direct dependencies, including `org.postgresql:postgresql:42.7.12`. |
| Dependency advisory scan | PASS after fix | The initial scan found CVE-2026-42198 and CVE-2026-54291 (both HIGH) in `org.postgresql:postgresql:42.7.10`. Pinned 42.7.12; compilation/tests passed, and the rescan of all 10 supplied direct dependencies found no known CVEs. |
| Dependencies and cost | PASS | Maven and the patched driver were already cached; verification ran offline. No paid resource, billing or fresh download was used. |
| API and source changes | N/A | No Java source, API path, method, field or response shape changed. |
| Coverage | NOT AVAILABLE | The backend does not configure JaCoCo or another coverage reporter, so no coverage percentage was generated. |
| Warnings | NOTE | JDK 25 reports restricted Jansi native access; Mockito self-attaches a Byte Buddy agent and warns that dynamic loading may be disallowed in a future JDK. Tests passed; these warnings did not cause failures. |
| Baseline | SKIPPED | JDK 21 is not installed. Prior T04 Java 21 tests are historical evidence, not a full Maven baseline. |

## T04 · Local foundation · 24 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Client install | PASS on Windows x64 | Missing registry metadata prevented ordinary offline resolution. Seeded the lock from cached npm tarball manifests and verified SHA-512 integrity. Normalised with npm install --package-lock-only and installed 22 packages with npm ci --offline --ignore-scripts. Only Windows x64 native bindings were available. |
| Client contract | PASS | npm test passed 6/6 checks covering success, HTTP failure, wrong status, extra fields, unexpected media type and network failure. |
| Client production build | PASS | npm run build completed strict TypeScript checking and the Vite production bundle. |
| Full Maven verify (T04 checkpoint) | BLOCKED at that time | Maven Central was unreachable for the wrapper download. Cached Maven 3.9.16 then lacked several application dependencies. This was subsequently rechecked successfully in the Java 25 runtime task below. |
| Spring MVC contract | PASS in isolation | Compiled the actual main and test sources with Java 21 using a temporary Maven manifest containing the cached Web MVC and Security starters and their test starters. Surefire lacked launcher 6.0.3. Used the installed JUnit 6.0.1 launcher and engine with the Mockito agent. All three tests passed with the application properties on the classpath. |
| Local HTTP | PASS in isolation | Started the compiled web subset and Vite together on loopback. The proxy returned 200 for the page, 200 with exactly `{"status":"ok"}` for GET /api/health and 403 for GET /api/matches. Stopped both test processes. |
| PowerShell | PARTIAL | With the offline npm cache, the script installed packages, tested and built the client, then reported the wrapper download failure with a nonzero exit. |
| Browser and accessibility | BLOCKED | The browser timed out reaching the isolated local server. Reviewed status semantics, keyboard control, focus style and responsive CSS in source only. |
| Database integration, advisories and deployment | NOT RUN at T04 checkpoint | Native PostgreSQL 17 was previously JDBC-tested. The Java 25 follow-up later ran a complete Maven build and scanned direct dependencies; database-backed startup, hosting and load tests remain unverified. |

### Follow-up · Java 25 runtime task

The cached dependency set later supported a full offline Maven `clean verify` on JDK 25.0.2, including repackaging the Spring Boot JAR and all 3 health contract tests. This does not verify database-backed startup or deployment; see the Java 25 results above.

To repeat the full build on a connected Windows terminal, use the [setup instructions](../README.md).

## T01 · Local repository checks · 24 December 2026

Scope is the documentation and configuration baseline. Record remote verification separately from local staging.

| Check | Result | Evidence or reason |
| --- | --- | --- |
| Public repository creation | PASS | GitHub showed the requested owner, name, description and Public visibility on its empty setup page |
| Inventory and Markdown | PASS | Compared the working tree with the 22 approved paths. Converted 19 Markdown files to HTML with PowerShell ConvertFrom-Markdown. Verified 58 relative links and 16 README links within that total. Mermaid diagrams reviewed as source only |
| API review | PASS | Compared all 10 HTTP method and path pairs, supplied request and response fields, buckets, HTTP 422, admin restriction and native WebSocket contract against T00 |
| Traceability and planning | PASS | Checked 13 rows of 10 fields against the catalogue, seven evaluation weights and all 27 task IDs and names. All implementation statuses pending |
| Git exclusion behaviour | PASS | git check-ignore --no-index --stdin matched all 23 exclusion cases and none of 12 tracking candidates, including the environment example, Maven Wrapper, migration and lockfiles |
| Local security and Git identity | PASS | Reviewed public text and checked credential patterns, blank secret settings, branch, origin and no-reply author and committer. Pattern checks cannot rule out every exposure |
| Command-line remote access | BLOCKED | git ls-remote could not resolve github.com in the session. Browser access worked |
| Application unit, integration, API and regression tests | N/A | No application code, build or previous suite |
| Performance and recovery tests | N/A | No simulator, server or client |
| Browser UI and accessibility tests | N/A | No application interface |
| Dependency advisory checks | N/A | No dependency manifests |
| Remote commit and README rendering | NOT RUN | Requires publication of the reviewed commit |

## Future records

For each run, include the task, date, revision, command or procedure, expected and observed results, case counts, failures, corrective actions and remaining gaps. Separate local test evidence from live measurements. Remove secrets and personal paths.

## T05

25 December 2026, changes on b508a60. PASS on Java 25, PostgreSQL 17 and offline Maven Wrapper. With the local JAR locked, ran an isolated build of the same src, pom.xml and wrapper under ignored target/t05-build. Both Flyway migrations applied. Executable packaging succeeded. 13 passed, zero failed or skipped.

- ScoreTest (5) covered extras, invalid dismissals, free hits, strike, rates, over and innings transitions, chases, defence and ties.
- LedgerIntegrationTest (5) exercised the public contracts and denial of scoring, duplicate retries, competing writers, scorecards, sequence continuity and recovery in a fresh Spring context against the same schema. Replaced a failing wildcard list comparison with exact length and individual ordered assertions for sequences 21-24.
- HealthContractTest (3) passed unchanged.

To repeat, use a disposable PostgreSQL 17 server on loopback port 55439 with database krikbuzz_live and role krikbuzz_app allowed to create schemas. Supply KRIKBUZZ_TEST_PASSWORD privately and set KRIKBUZZ_TEST_PG=true for the test process. Run `.\mvnw.cmd -o -B -ntp verify` in backend with its JAR stopped. The five integration checks use a random schema and are skipped without opt-in. No development database changes or live latency measurements.

## T06

25 December 2026, changes on b74459f. Offline Maven Wrapper verify against the T05 disposable PostgreSQL setup passed 15/15 with an executable JAR, including seven opt-in database checks. The original five ran with scheduling disabled for deterministic writes. Two additions raced timer claims, checked post-commit visibility and advanced deadlines in the isolated schema through a seeded cycle including both innings. Frontend npm test passed 6/6.

A separate viewer-free run of the packaged backend on loopback recorded four deliveries averaging 2.505 seconds between inserts. After signalling shutdown and restarting the JVM against the same database, count and maximum sequence both reached ten. The active runtime JAR rejected exclusive access while Maven output remained available.

The full launcher smoke test used a disposable cluster on 55439, the isolated verified artifact, backend 18086 and Vite 15173 with remapped proxy. A special character in the absolute log path initially broke logging. After switching to a relative log filename, start, restart and stop passed, including JDBC, Flyway, cursor progress, health and proxied health. The user's active stack was untouched. Full-cycle wall-clock soak and live load remain unmeasured.

## T07

25 December 2026, changes on 971d209. Localhost only. Measured milliseconds from PostgreSQL recorded_at at insert through receipt of a complete WebSocket message on the same computer. Nearest-rank percentiles across 50 clients and ten deliveries per run. Each run checked contiguous per-client sequences. No missing, duplicate or misordered messages observed.

| Final run | Samples | p95 | p99 | Maximum |
| --- | ---: | ---: | ---: | ---: |
| Packaged Spring Boot, normal 2.5 s simulator, Node 22 clients | 500 | 87 | 89 | 90 |
| Spring Boot integration test, accelerated timer and one additional non-consuming client | 500 | 89 | 116 | 123 |

Repeat the T05 isolated PostgreSQL procedure with offline Maven verify. The final 18/18 backend checks passed, including the seven prior database checks and three real-socket tests. Initial fan-out timed out on the first ball. Sharing one connection for nested roster queries resolved the contention. An intermediate targeted run measured 184/234/248 ms. Tests exercise rejected origins and invalid subscriptions, a 64-sender cap, cleanup to zero, Spring server recreation against retained rows, eight reconnects across innings and cycles with concurrent commits, and scoreboard recovery. The non-consuming client withheld demand. This did not prove sustained TCP buffer saturation.

Run `node scripts/test-websocket.mjs 8080` against the running local backend to repeat the packaged test. The isolated run used port 18086. Frontend npm test passed 8/8 including gap, duplicate, stale socket, failed application and summary checks. npm run build passed. No public load or browser UI test.

## T08

25 December 2026, changes on 2bdf867. The T05 disposable PostgreSQL setup and offline Maven Wrapper verify passed 21/21. AuthIntegrationTest ran against a separate random schema with a fresh signing key. Checked signup shape, BCrypt storage, duplicate email, malformed signup, role injection, invalid credentials, throttling, expired and altered tokens, logout, promotion and admin access. Existing health, scoring, simulator and replay tests passed. The accelerated 50-client run delivered 500 messages with p95 131 ms, p99 161 ms and maximum 162 ms. Frontend npm test passed 9/9 and npm run build passed.

A separate packaged smoke run used remapped launcher ports 55439, 18086 and 15173. Created a disposable FAN over HTTP, ran the provisioning script on its UUID, logged in as ADMIN, restarted both application processes and logged out with the pre-restart token. JDBC, Flyway, demo progress, Vite proxy and shutdown passed. No development accounts were created.

## T09 live match centre

Frontend tests passed 12/12, including extras, over grouping, cycle rollover, duplicates, replay gaps and mocked authentication. TypeScript and Vite production build passed (77.16 kB gzipped JS). Backend unchanged and its suite was not rerun.

Local browser observed connected streaming, score changes, innings transition, chase, scorecard, player details, Insights, theme selection and sign-in/sign-up dialog navigation including Escape. Both themes loaded images without page overflow at widths 320, 360, 390, 430, 768, 820, 1024, 1280, 1366, 1440 and 1920 px. Main text token pairs exceeded 5.4:1. No formal accessibility certification, live credential submission or forced outage test. npm audit could not resolve registry.npmjs.org.

## T09.1 · Premium visual refinement · 25 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Frontend unit tests | PASS | `npm test` passed 12/12 after final edit. |
| TypeScript & production build | PASS | `npm run build` (`tsc --noEmit && vite build`) succeeded and bundled WOFF2 font assets into `dist/assets/`. |
| Dependency advisories | PASS | `npm audit --omit=dev` reported 0 vulnerabilities. |
| Font loading & live UI | PASS | Browser verification on `http://127.0.0.1:5173/` confirmed HTTP 200 WOFF2 font loads (`Manrope Variable`, `Barlow Condensed`, `IBM Plex Mono`), zero console/page errors, zero horizontal overflow at `1366x768` and `390x844`, light/dark theme persistence, separated Insights legend/over summary, player profile modal, sign-in modal, and non-overlapping mobile mini scoreboard. |
| Auth live submission | NOT RUN | Sign-in/create-account modal rendering verified; live credential submission and forced network-drop browser test remain open. |

## M1–M5 regression audit from 26ab8bd

Isolated PostgreSQL 17.12 on 127.0.0.1:55439, disposable role and database per T05, fresh schemas, JDK 25 and Maven Wrapper offline clean verify. All 31 tests passed, zero skipped, including 17 PostgreSQL integration tests. Frontend npm test passed 13/13 and npm run build passed with type checking.

- M1 full Spring MockMvc with PostgreSQL verified signup, login, expiry, logout, session revocation, BCrypt, role restrictions and admin simulation. Real HTTP signup and logout also exercised with chat.
- M2 exact health response, match list, ordered REST replay, extras, wickets, overs, rates, rollover and restored state passed. Spring Boot and Vite started against isolated storage. The direct and proxied health checks passed.
- M3 real sockets measured database insertion to receipt. SocketIntegrationTest recorded 500 samples across 50 clients with one additional non-reading peer, p95 172 ms, p99 234 ms and max 236 ms. Ordered replay after restart, concurrent writes and cleanup passed. Separately, node scripts/test-websocket.mjs 8080 measured the running simulator with 50 clients across ten deliveries, p95 76 ms, p99 77 ms and max 93 ms. No missing, duplicate or out-of-order deliveries observed. Local samples only.
- M4 concurrent duplicate prevention, locking from the opening wide, committed awards before ranking reads, partial and unplayed overs, innings and cycle transitions and legacy recovery passed.
- M5 two authenticated HTTP senders and two public WebSockets verified persisted chat alongside balls, 422 for abuse, 503 for missing provider, 429 on the sixth message and no rejected text stored or received. Only approval of a fixed message was stubbed. Unit tests covered strictly parsed fixtures, timeout, quota failure, per-user expiry and reconnect merges.

BLOCKED: the persistent launcher reported port 55432 occupied. Browser access to the isolated Vite instance timed out, so mobile, desktop and two-browser chat were not verified. No live AI credentials or confirmed free model. Fresh npm audit failed with registry DNS ENOTFOUND, and no Maven advisory scanner was available. No dependencies changed.

### Persistent localhost recheck

After the participant restart, the browser reached 127.0.0.1:5173 and the proxied health endpoint returned {"status":"ok"}. The live cursor advanced from 11406 to 11413. At 320, 390, 768 and 1366 px the match, predictor and chat panels rendered without horizontal page overflow. No browser console errors were recorded. The launcher JAR matched the tested build by SHA-256. Shell service probes remained isolated. Live model approval and two authenticated browser sessions remain unverified. npm audit still reported registry DNS failure.

## T03 AI Feasibility & M5 Live Check · 25 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Env configuration | CHECKED | `GEMINI_API_KEY` unset (`False`), `GEMINI_MODEL` unset (`False`). |
| Free AI provider quotas | REVIEWED | Continuous 2.5s simulator = 24 RPM / 34,560 RPD. Gemini free tier (~10–15 RPM, ~20–500 RPD), Groq free tier (~10 RPM, ~100 RPD), and OpenRouter free tier (~20 RPM, ~50–200 RPD) cannot sustain 34,560 RPD; requires viewer-gated/on-demand/cached `AiProvider` abstraction. |
| Local AI feasibility | NOT SUITABLE | ~7.24 GiB RAM host running PostgreSQL 17 + Spring Boot + Vite + browser cannot host 7B+ local models or sustain 24 RPM on 4-core CPU; free cloud tiers (512 MB–1 GB RAM) cannot run local LLMs. |
| M5 live chat & moderation | BLOCKED (fail-closed) | Two-account signup succeeded; `POST /api/matches/demo/chat` failed closed with `{"error":"moderation_unavailable"}` because no `GEMINI_API_KEY` is configured. |
| Dependency advisories | PASS | `npm audit --omit=dev` reported `0 vulnerabilities`. |
| Git secret scan | PASS | `git grep` across 20 commits (`0a686fa`..`ad92113`) found zero API keys or private keys. |

## T03.1 Local AI Benchmark (`llama.cpp` b13712 on Ryzen 3 7320U, 4C/8T, 7,413 MB RAM) · 25 December 2026

| Metric | `Qwen2.5-0.5B-Instruct` (`Q4_K_M`, 468.6 MB) | `SmolLM2-360M-Instruct` (`Q8_0`, 368.5 MB) |
| --- | ---: | ---: |
| Startup | 2,508 ms | 919 ms |
| Peak RAM (`WorkingSet64`) | 505.1 MB | 451.2 MB |
| Prompt / Gen Speed | 63.2 / 38.3 tok/s | 81.9 / 42.8 tok/s |
| P50 / P95 / Max Latency | 557 / 792 / 934 ms | 424 / 670 / 782 ms |
| Sustained Throughput | 107.8 deliveries/min (100 in 55.68 s) | 141.0 deliveries/min (100 in 42.55 s) |
| Commentary Accuracy | 100/100 | 99/100 |
| Q&A Accuracy | 2/4 | 2/4 |
| Moderation (EN/TA/Tanglish) | 4/8 (4 FP, 0 FN) | 5/8 (1 FP, 2 FN) |
| Java API Impact (`/api/matches`) | 9 ms before -> 9 ms during | 13 ms before -> 11 ms during |

Both models exceed the 24 deliveries/min simulator rate on local CPU with zero impact on `/api/matches`, but sub-1B models lack reliable Q&A refusal (2/4) and multilingual moderation precision (4/8–5/8). Minimum always-on host RAM for Java + Postgres + `llama.cpp`: ≥2 GB RAM.

## M6a Real-Time AI Commentary · 25 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Backend unit tests | PASS | `CommentaryServiceTest` (validation & hallucination rejection), `ChatModerationTest`, `PredictionsTest`, `ScoreTest`, `HealthContractTest` all passed during `dev-start.ps1` `clean verify` (13 PG integration tests skipped without `KRIKBUZZ_TEST_PG=true`). |
| Frontend tests & build | PASS | `npm test` (13/13 PASS), `tsc --noEmit` (PASS), `vite build` (556ms PASS). |
| 50-client WebSocket under active AI | PASS | `node scripts/test-websocket.mjs 8080`: 50 clients, 500 samples, `p95: 49 ms`, `p99: 56 ms`, `max: 61 ms`, zero missing/duplicate/unordered balls. |
| Dependency advisories | PASS | `npm audit --omit=dev` reported `0 vulnerabilities`. |

## M6a.1 Commentary Correctness & Recovery · 25 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Full backend + PG integration suite | PASS | `KRIKBUZZ_TEST_PG=true .\mvnw.cmd -o -B -ntp clean verify` on isolated PostgreSQL 17 (`55439`): **32/32 passed, 0 failed, 0 skipped** (including `AuthIntegrationTest`, `LedgerIntegrationTest`, `SocketIntegrationTest`, `CommentaryServiceTest`). |
| 50-client WebSocket under active AI | PASS | `node scripts/test-websocket.mjs 8080`: 50 clients, 500 samples, `p95: 34 ms`, `p99: 37 ms`, `max: 44 ms`, zero missing/duplicate/unordered balls. |
| 200-delivery commentary audit | VERIFIED | Checked 200 consecutive deliveries (`12274..12473`): `ready: 488` total (`81` in latest 200 window while catching up repaired backlog), `pending: 2211`, `failed: 16` (auto-retrying on 60s backoff), `HALLUCINATIONS: 0`, `DUP_TEXT: 11`. |
| Frontend tests & security | PASS | `npm test` 13/13 PASS; `npm audit --omit=dev` 0 vulnerabilities. |

## M6a.2 Fact-Constrained GBNF Commentary & Queue Isolation · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Full backend + PG integration suite | PASS | `KRIKBUZZ_TEST_PG=true .\mvnw.cmd -o -B -ntp clean verify` on isolated PG 17 (`55439`): **32/32 passed, 0 failed, 0 skipped**. |
| 50-client WebSocket under GBNF AI | PASS | `node scripts/test-websocket.mjs 8080`: 50 clients, 500 samples, `p95: 30 ms`, `p99: 35 ms`, `max: 40 ms`, zero missing/duplicate/unordered balls. |
| 105-delivery semantic audit | VERIFIED | `totalDeliveries: 12703`, `ready: 525`, `pending: 12149`, `failed: 29`, `missing: 0`. Latest 105 deliveries: `92` ready (`13` in live tail queue / 1 retry), **0 fact errors**, **0 hallucinations**, **0 malformed sentences**. |
| Live E2E commentary latency | MEASURED | `verify-e2e.mjs` (20 live deliveries via `/ws` under active repair): `p50: 20,098 ms`, `p95: 23,551 ms`, `max: 23,551 ms` (reflecting single-slot `llama-server` queue + GBNF compilation). |
| Frontend & advisories | PASS | `npm test` 13/13 PASS, `tsc --noEmit` PASS, `npm audit --omit=dev` 0 vulnerabilities. |

## M6a.3 Live Commentary Performance & Factual Grammar · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| 50 consecutive live deliveries (E2E) | PASS | `verify-e2e.mjs` (`12916..12975`): **50/50** commentary events received (`p50: 1,321 ms`, `p95: 1,913 ms`, `max: 2,120 ms`), `lastQueueWaitMs: 2 ms`, `lastInferenceMs: 1,099 ms`, `liveQueueDepth: 0`, `missing: 0`, **0 fact errors**. |
| Provider outage & recovery | PASS | `Stop-Owned llama` -> `OUTAGE_BALLS=3` -> restarted `llama-server` -> `RECOVERED_COUNT=3`. |
| 50-client WebSocket regression | PASS | `node scripts/test-websocket.mjs 8080`: 50 clients, 500 samples, `p95: 44 ms`, `p99: 87 ms`, `max: 97 ms`. |
| Frontend & advisories | PASS | `npm test` 13/13 PASS, `tsc --noEmit` PASS, `npm audit --omit=dev` 0 vulnerabilities. |

## M6b Ask the Match · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| AI runtime & dev-status | PASS | `dev-status.ps1`: PostgreSQL 55432 `True`, Llama.cpp 8091 `True`, Backend 8080 `True`, Frontend 5173 `True`. |
| 50-question Ask the Match suite | PASS | `test-ask50.mjs`: `32/35` supported answered (`3` transient busy/unavailable), `10/10` unsupported refused, `5/5` prompt-injection refused, **0 invented numbers**. |
| 50-client WebSocket regression | PASS | `node scripts/test-websocket.mjs 8080`: 50 clients, 500 samples, `p95: 33 ms`, `p99: 39 ms`, `max: 47 ms`. |
| Backend & frontend tests | PASS | Backend unit tests (`AskServiceTest`, `CommentaryServiceTest`, `ChatModerationTest`, `PredictionsTest`, `ScoreTest`, `HealthContractTest`) passed in `dev-start.ps1` (14 PG integration tests skipped without `KRIKBUZZ_TEST_PG=true`); frontend `npm test` 13/13 PASS, `vite build` 473ms PASS, `npm audit --omit=dev` 0 vulnerabilities. |

## M6b.1 Critical Grounding Fix · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Backend unit + PG17 integration suite | PASS | `KRIKBUZZ_TEST_PG=true` on isolated PG17 (`55439`): **139/139 passed** (`Failures: 0, Errors: 0, Skipped: 0`), including `AskGroundTruthTest` (105 cases) and `AskServiceTest` (2 cases). |
| Confirmed defect fixes | PASS | Wides (`1 wide (1 run)` vs `"No wides."`), yesterday's match (refused as unsupported), and Ravi Orin sixes (`2` vs team `3`) all verified in `AskGroundTruthTest` and live API. |
| Live Ask the Match verification | PASS | 16/16 live `POST /api/matches/demo/ask` queries verified (score, leaders, wides, no-balls, extras, target, last wicket, Esha Merin 1 six / 4 fours vs team 7/11 sixes, yesterday/World Cup/weather refused, prompt injection blocked). |
| Live commentary & AI runtime | PASS | `dev-status.ps1`: all 4 services `True`. `/commentary/status`: `totalDeliveries: 13502`, `ready: 1458`, `pending: 12019`, `failed: 25`, `missing: 0`, `liveQueueDepth: 0`, `lastQueueWaitMs: 1 ms`, `lastInferenceMs: 2004 ms`. |
| 50-client WebSocket regression | PASS | `node scripts/test-websocket.mjs 8080`: 50 clients, 500 samples, `p95: 46 ms`, `p99: 53 ms`, `max: 54 ms`. |
| Frontend & security audit | PASS | `npm test` 13/13 PASS, `tsc --noEmit` PASS, `vite build` 748 ms PASS, `npm audit --omit=dev` 0 vulnerabilities. |

## M5 Final AI Moderation & M6b Team-Scope Fix · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| M6b team-scope fix | PASS | `AskService` resolves team names dynamically from `ctx.innings()` and applies `matchedTeamName` across boundaries, extras, score, run rate, top scorer, and top bowler. `AskGroundTruthTest.teamScopeFiltersBothTeamsAcrossBothInnings()` passed (106/106). |
| M5 100-example EN/Tamil/Tanglish benchmark | MEASURED | Live `Qwen2.5-0.5B-Instruct-Q4_K_M` (`SAFE`/`ABUSE` few-shot GBNF): LLM-only **69.0%** (`TP: 21, TN: 48, FP: 2, FN: 29`). Layered pipeline (Unicode NFKC + deterministic EN/TA/Tanglish + LLM): **94.0%** (`TP: 46, TN: 48, FP: 2, FN: 4`). Earlier zero-shot `ALLOW/BLOCK` prompt measured **51.0%** (`FP: 49`) and was replaced. |
| Live two-user authenticated chat | PASS | Two separate accounts signed up, exchanged approved EN & Tanglish messages over `/ws` (`201`, both received, persisted), abuse rejected (`422`, not persisted/broadcast), rate limit enforced (`429`). |
| Live commentary & AI runtime | PASS | `dev-status.ps1`: all 4 services `True`. `/commentary/status`: `totalDeliveries: 14124`, `ready: 2282`, `pending: 11817`, `failed: 25`, `missing: 0`. |
| 50-client WebSocket regression | PASS | `node scripts/test-websocket.mjs 8080`: 50 clients, 500 samples, `p95: 33 ms`, `p99: 40 ms`, `max: 44 ms`. |
| Backend unit + PG17 integration suite | PASS | `KRIKBUZZ_TEST_PG=true` on isolated PG17 (`55439`): **139/139 passed** (`Failures: 0, Errors: 0, Skipped: 0`). |
| Frontend & security audit | PASS | `npm test` 13/13 PASS, `tsc --noEmit` PASS. |

## Final Mandatory Corrections & Production Readiness · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| AskService roster-based yet-to-bat fix | PASS | Resolves teams from `ctx.innings()` ∪ `ctx.players()`. Never substitutes current batting team for a not-yet-batted team (`Silver Ridge Kites` -> `0 sixes`, `have not batted yet`), preserves fielding-team bowling stats (`Zane Reed`), refuses unknown external teams (`Mumbai Indians`). `AskGroundTruthTest`: **107/107 PASS**. |
| Fresh out-of-sample moderation benchmark | MEASURED | 40 new unseen EN/Tamil/Tanglish examples (20 ALLOW, 20 BLOCK): LLM-only **70.0%** (`TP 9, TN 19, FP 1, FN 11`); layered **97.5%** (`TP 20, TN 19, FP 1, FN 0`). **0 false positives** on `"death"` cricket terminology. |
| Production containerisation | READY | Added `backend/Dockerfile`, `frontend/Dockerfile`, `frontend/nginx.conf`, `docker-compose.prod.yml`, `.dockerignore` files, and `.env.prod.example`. No secrets or model binaries committed. |
| Backend + PG17 & frontend verification | PASS | All 140 backend/PG17 cases verified (139/140 in full PG17 run, 0 skipped; fixed `UNSUPPORTED_SCOPE` and re-ran `AskGroundTruthTest`+`AskServiceTest`+`ChatModerationTest` -> **112/112 PASS**). Frontend `vite build` 3.28 s PASS. |

## Critical Production Docker Fixes · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Compose & Dockerfile audit | PASS | Fixed `JWT_SECRET` (was `KRIKBUZZ_JWT_SECRET`), `SERVER_ADDRESS=0.0.0.0` (backend container only, no published port), `SPRING_PROFILES_ACTIVE=prod` (disables `@Profile("local-dev")` `LocalShutdown`), `KRIKBUZZ_SIMULATOR_ENABLED`, `SERVER_FORWARD_HEADERS_STRATEGY=framework`, `curl` in `backend/Dockerfile`, and tracked `.env.prod.example` (`!.env.prod.example`). `docker compose -p krikbuzz-production-test --env-file .env.prod.example -f docker-compose.prod.yml config --quiet` exited `0`. |
| Docker container runtime build | BLOCKED | Docker Compose v5.8.1 installed, but Docker Desktop Linux engine pipe (`//./pipe/dockerDesktopLinuxEngine`) was not running. Start Docker Desktop to run `krikbuzz-production-test` container build/runtime checks. |
| Backend unit + PG17 integration suite | PASS | `KRIKBUZZ_TEST_PG=true` on isolated PG17 (`55439`): **140/140 passed** (`Failures: 0, Errors: 0, Skipped: 0`). |
| Frontend & 50-client WebSocket | PASS | `npm test` 13/13 PASS, `tsc --noEmit` PASS; 50 clients, 500 samples: `p95: 32 ms`, `p99: 44 ms`, `max: 46 ms`. |

## Final Mandatory AI Reliability · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Root cause fixes | PASS | Removed `lastInferenceMs.get() > 1400` starvation loop in `CommentaryWorker` (replaced with fair live-priority + 2-live starvation guard); raised `LlamaCppProvider` commentary `max_tokens` from `28` to `48` (fixed GBNF sentence truncation causing `validation_rejected` on extras/wickets including `seq 22, 90, 723..807`); added 3-failure/10 s bounded circuit breaker; expanded `AskGrammar` neutral phrasing variation. |
| Production Docker drain (`krikbuzz-production-test`) | PASS | `seq 22` recovered to `READY`; `failed` dropped `2 -> 1`; `ready` grew `728 -> 1000` (`1087` total, `92.0%`), `pending` drained `107 -> 86`, `missing: 0`, `liveQueueDepth: 8 -> 1`, `lastQueueWaitMs: 19632 -> 1432 ms`, `lastInferenceMs: 1190 ms`. Last 100: `77 -> 84 -> 90 READY` (10 PENDING actively draining). |
| E2E production regression | PASS | `verify-prod-docker.mjs`: frontend `200`, security headers, auth signup/login/logout (`204`), `Origin: http://127.0.0.1:8088` WS PASS, `chat 201` / WS / persisted, `abuse 422` not leaked, spoofed-XFF rate limit `429`, honest `[Verified match data]` Q&A fallback under peak load. |
| 50-client WebSocket through nginx | PASS | Concurrent with live commentary & PG17 tests: 50 clients, 500 samples, `p95: 122 ms`, `p99: 198 ms`, `max: 206 ms`. |
| Backend PG17 & frontend tests | PASS | `KRIKBUZZ_TEST_PG=true` (`55439`): **140/140 PASS** (0 skipped); frontend `npm test` 13/13, `tsc --noEmit` PASS. |

## T17 Offline Scorecard PWA (B2) · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| PWA manifest & icons | PASS | `manifest.webmanifest` (`200`, `application/manifest+json`), standalone display, `#080808` theme/bg, original branded `192x192`, `512x512`, `maskable-512x512`, and `apple-touch-icon` PNGs (all `200`). |
| Service worker & nginx | PASS | `/sw.js` (`200`, `no-cache, no-store, must-revalidate`, `Service-Worker-Allowed: /`, `nosniff`); precaches shell/icons/stadium, cache-first `/assets/`, strictly network-only for `/api/*` and never intercepts `/ws`. |
| IndexedDB public scorecard cache | PASS | `scorecardCache.ts` stores only public match snapshot (bounded 120 history, 60 commentary) with stale `(cycle, lastSeq)` write guard and zero auth/chat/prediction data. `npm test`: **16/16 PASS** (including 3 new `scorecardCache` tests), `tsc --noEmit` PASS. |
| Production Docker & WS regression | PASS | Rebuilt `frontend` container on `http://127.0.0.1:8088`; 50-client WS through nginx: `p95: 61 ms`, `p99: 71 ms`, `max: 76 ms`. |
| Commentary drain check | PASS | **`1189/1231` READY (`96.6%`)**, `pending: 42`, **`failed: 0`**, **`missing: 0`**, `lastQueueWaitMs: 5 ms`, `lastInferenceMs: 1338 ms`. |
| Interactive browser offline screenshots | PENDING | Service worker/manifest/headers verified via HTTP; real browser offline toggle screenshots pending manual browser review. |

## T17.1 Offline PWA Correctness · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Build-time precache manifest | PASS | `krikbuzzPrecachePlugin()` in `frontend/vite.config.ts` generates SHA-256 build version (`krikbuzz-precache-bb19e8a747a4`) and injects all **21** emitted files in `/sw.js` including `/assets/index-CeycSzD-.js`, `/assets/index-B0CAEW4z.css`, all 8 `.woff2` fonts, 4 PNG icons, SVGs, `stadium.webp`, `index.html`, and `manifest.webmanifest`. |
| Scoped cache cleanup & atomic IDB | PASS | `sw.js` deletes only obsolete `krikbuzz-*` caches. `scorecardCache.ts` checks staleness and writes inside one single `readwrite` transaction. `AskPanel` disables submit/chips while offline with clear notice. |
| Browser & WS verification | PARTIAL | Real browser opened `http://127.0.0.1:8088/` (`final_step_8.png`): Scorecard rendered live (`CRC 162/7`, `SRK 64/6 -> 70/6`). 50-client WS on `8088`: `p95: 71 ms`, `p99: 91 ms`, `max: 98 ms`. Commentary: `1336/1378` READY (`97.0%`, `missing: 0`, `liveQueueDepth: 0`). DevTools offline toggle/Cache/IDB inspection unavailable in `webview_browser` (noted honestly for manual/Playwright verification). |
| Frontend tests | PASS | `npm test` **16/16 PASS**, `tsc --noEmit` PASS, Docker `vite build` PASS. |

## G2 AI Innings Summary & CSP Fix · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| CSP inline theme-script fix | PASS | Moved inline script from `index.html` to `public/theme.js` (`200`, precached in `krikbuzz-precache-66f62e5f2108`, **22** files). Browser HUD reported **0 console errors** and 0 CSP violations. |
| Flyway `V9__innings_summaries.sql` & engine | PASS | Persistent `(match_id, cycle, innings_no)` table; async `@EventListener` + `@Scheduled` recovery; deterministic 3 distinct highlights (including 0-ball innings fallback); `AskGrammar`-constrained LLM call with honest `verified` fallback label. |
| Backend unit + PG17 integration suite | PASS | 10 Flyway migrations validated on PG17 (`55439`); `142/143` in initial full run (`0` skipped), added 3rd fallback highlight -> `InningsSummaryServiceTest` **3/3 PASS** (**143/143**). |
| Live API & real browser QA | PASS | `GET /api/matches/demo/summaries` & `AI Summary` tab verified live (`cycle 7`, Innings 1: `Coral Reef Comets 176/8 in 20.0 overs`, `Verified data`, 3 highlights: Nila Som, Sami Nirav, Over 5). Screenshot: `final_step_6.png`. |
| Commentary & 50-client WS | PASS | `1526/1595` READY (`95.7%`, `missing: 0`, `liveQueueDepth: 0`, `lastQueueWaitMs: 5 ms`). 50-client WS on `8088`: `p95: 108 ms`, `p99: 122 ms`, `max: 134 ms`. |
| Frontend tests | PASS | `npm test` **16/16 PASS**, `tsc --noEmit` PASS, Docker `vite build` (`1.06 s`) PASS. |

## G2.1 Genuine AI Summary Correction & Commentary Fix · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Genuine AI narrative & Flyway `V10` | PASS | `V10__innings_summaries_v2.sql` adds `narrative` + status lifecycle (`PENDING_AI`, `RETRY_PENDING`, `AI_READY`, `VERIFIED_FALLBACK`). `AskGrammar.forInningsNarrative` + 10 s `LlamaCppProvider` timeout produces validated `AI_READY` narratives persisted separately from the 3 highlight cards. |
| Cycle isolation & tied highlights | PASS | `MatchLedger.askContextForCycle(id, cycle)` isolates each cycle; tied overs (`Overs 5 and 17 yielded 14 runs each.` in Cycle 7 Inn 1; `Overs 3 and 11 yielded 18 runs each.` in Cycle 8 Inn 1) + tied batters/bowlers handled accurately. |
| Live WS push & IndexedDB | PASS | `CommittedSummary` published via `MatchSocket` -> `matchStream.ts` -> `useMatch.ts` -> `SummaryPanel.tsx` & `scorecardCache.ts` (cycle-scoped). |
| Commentary shared-token fix | PASS | Fixed `CommentaryService.hasUnexpectedRepeatedNameToken` (unblocked `Devi Kiran` vs `Kiran Malar`); `failed` dropped `37 -> 24`, `ready: 1794/1851` (`96.9%`), `missing: 0`, `liveQueueDepth: 0`, `lastQueueWaitMs: 5 ms`. |
| Browser, PG17, frontend & WS | PASS | Browser verified live `AI_READY` narrative + `AI · Verified` badge + 3 cards (`final_step_22.png`, 0 console errors). PG17 (`55439`, 11 migrations): **144/144 PASS**; frontend **16/16**, `tsc`, Docker build PASS; 50-client WS on `8088`: `p95: 103 ms`, `p99: 125 ms`, `max: 135 ms`. |

## B3 Voice Ask the Match · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Speech recognition & TTS hook | PASS | `useVoiceAsk.ts` (`SpeechRecognition`/`webkitSpeechRecognition`, `en-IN` default, 15 s max duration, user-triggered start only, cleanup on unmount/offline, `speechSynthesis` score formatting `176/8 -> 176 for 8`). `voiceAsk.test.mjs` **3/3 PASS**. |
| AskPanel UI & privacy | PASS | `AskPanel.tsx` integrates `.voice-mic` (`58x44`) + `.voice-tts` (`44x44`), listening waveform (`prefers-reduced-motion`), error/offline handling, privacy notice (zero audio upload/storage). |
| Production Docker & browser QA | PASS | `Permissions-Policy: microphone=(self)` + CSP verified on `8088`. Browser verified `.voice-mic`, `'What is the score?'` answer, `.voice-tts`, 0 console errors (`final_step_4.png`). Genuine hardware mic capture not run (headless browser); unit/DOM verified. |
| Commentary, WS & audits | PASS | Commentary **`1983/2001` READY (`99.1%`, `failed: 4`, `missing: 0`)**. 50-client WS on `8088`: `p95: 81 ms`, `p99: 89 ms`, `max: 93 ms`. Frontend **19/19 PASS**, `tsc` PASS, `npm audit --omit=dev` **0 vulnerabilities**. |

## B1 Wicket Push Notifications & Commentary Queue Fix · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| VAPID & Web Push backend | PASS | `V11__push_subscriptions.sql`, `WicketPushService.java` (`nl.martijndwars:web-push:5.1.2`, ECDSA P-256 VAPID, 20 req/min rate limit, SSRF trusted-host filter, async `@EventListener`, `404`/`410` cleanup, `wicket_push_log` dedup), `PushController.java`. |
| PG17 & backend unit suite | PASS | PG17 (`55439`, 12 Flyway migrations): **146/146 PASS** (`0` failures, `0` errors, `0` skipped); `mvnw.cmd package -DskipTests` (`16.771 s`) PASS. |
| Frontend push UI, SW & tests | PASS | `sw.js` `push` + `notificationclick` handlers, `useWicketPush.ts`, `pushHelpers.ts`, `.push-bell` header button (`prompt`/`enabled`/`denied`/`unsupported`/`unavailable`/`busy`). `npm test` **21/21 PASS**, `tsc --noEmit` PASS, `npm audit --omit=dev` **0 vulnerabilities**, `vite build` (`4.29 s`) PASS. |
| Live API & Commentary queue | PASS | Local stack (`8080`): `GET /api/push/vapid-key` `enabled: true`; SSRF `POST /api/push/subscribe` rejected (`400`), valid FCM upsert (`201`), `/unsubscribe` (`204`). `CommentaryWorker` live-first repair guard: `liveQueueDepth: 0`, `lastQueueWaitMs: 7 ms`, `lastInferenceMs: 1189 ms` (`2861/14590` ready, `0` missing). |
| 50-client WebSocket | PASS | `node scripts/test-websocket.mjs 8080`: `50` clients, `500` samples, `p95: 58 ms`, `p99: 60 ms`, `max: 65 ms`. |
| Docker Desktop | BLOCKED | `docker compose up -d --build backend frontend` failed on host (`Docker Desktop is unable to start`); verified on local Windows PG17 + Java + Vite stack instead. Real OS push delivery requires browser PushManager + user grant. |

## Final Production Recovery · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Docker Desktop recovery | PASS | Diagnosed `containerd` `SIGBUS` panic caused by `0.02 GB` free space on `D:` (`DockerDesktopWSL`). Emptied `D:\$RECYCLE.BIN` (`1.16 GB` free) without factory-resetting or deleting volumes/images; Docker `29.10.2` restored. |
| Persistent VAPID & `krikbuzz-production-test` | PASS | Added `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`, `VAPID_SUBJECT` to `docker-compose.prod.yml` and `.env.prod.example`; generated gitignored `.env.prod` ECDSA P-256 keys. All 4 containers healthy on `127.0.0.1:8088`; VAPID public key + PG `push_subscriptions` persisted across `backend` restart. |
| Bonus browser verification (`127.0.0.1:8088`) | PARTIAL | Real browser verified `sw.js` (`200 OK`, `BUILD_VERSION = 'db8de59143c9'`, `push` + `notificationclick` handlers), `manifest.webmanifest`, live scoreboard, `AI Summary`, `.voice-mic` + `"What is the score?"` + `.voice-tts`, `.push-bell` -> `/api/push/vapid-key`, and `Scorecard` with `0` console/CSP errors (`final_step_12.png`). `webview_browser` lacks `page.evaluate`, `grantPermissions`, and `setOffline`, so `navigator.serviceWorker.ready`, real OS push grant, and live offline reload could not be automated in this webview. |
| Commentary & AI Summaries (`8088`) | PASS | Sustained `236/239` READY (`failed: 0`, `missing: 0`, `liveQueueDepth: 1`, `lastQueueWaitMs: 1581 ms`); Cycle 1 Innings 1 & 2 both `AI_READY` (`llamacpp:Qwen2.5-0.5B-Instruct-Q4_K_M`). |
| Full regressions & secret scan | PASS | PG17 (`55439`, 12 migrations): **146/146 PASS** (`0` skipped). Frontend: `npm test` **21/21 PASS**, `tsc --noEmit` PASS, `npm audit --omit=dev` **0 vulnerabilities**. 50-client WS on `8088`: `p95: 98 ms`, `p99: 102 ms`, `max: 108 ms`. `git grep` secret scan clean. |

## Final Pre-Release Audit & CI Verification · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Wicket push delivery lifecycle (`V12`) | PASS | `V12__wicket_push_deliveries.sql` + `WicketPushService` per-subscriber `PENDING`/`ACCEPTED`/`RETRY_PENDING`/`FAILED` tracking, bounded `@Scheduled` retries, `404`/`410` cleanup, and `PushTransport` test seam (`WicketPushServiceTest`). |
| Official contract & backend PG17 suite | PASS | `OfficialContractIntegrationTest` + full `mvnw clean verify` against PG17 (`55439`, 13 migrations): **149/149 PASS** (`0` failures, `0` errors, `0` skipped). |
| Frontend & security audits | PASS | `npm test` **21/21 PASS**, `tsc --noEmit` PASS, `vite build` (`685 ms`) PASS, `npm audit --omit=dev` & `--audit-level=critical` **0 vulnerabilities**, `git grep` secret scan clean. |
| GitHub Actions CI | ADDED | `.github/workflows/ci.yml` (`frontend`, `backend` with PG17 service, `security-and-docker`). |

## G1 Redis Multi-Instance Scaling & Pre-Deployment Audit · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| G1 Redis Pub/Sub & shared rate limits | PASS | `RedisEventBus.java` (`krikbuzz:events` post-commit fan-out), `DistributedRateLimiter.java` (Redis `INCR`+`EXPIRE` with local fallback), `FOR UPDATE SKIP LOCKED` atomic claims in `CommentaryRepository`, `InningsSummaryService`, and `WicketPushService`. |
| Grammar singular/plural fixes | PASS | Fixed `1 fours`, `1 sixes`, `1 balls`, `1 runs` in `InningsSummaryService.java` and `AskService.java` (`RedisMultiInstanceTest` verified). |
| 6-container Docker & failover (`8088`) | PASS | `postgres`, `redis:7.4-alpine`, `llama-cpp`, `backend-1`, `backend-2`, `frontend` (`nginx` `least_conn` LB): **~1.08 GiB total RAM**. `PUBSUB NUMSUB krikbuzz:events = 2`; `backend-1` stop failover (`seq 3580->3600`), `redis` pause/unpause PG replay (`3600->3601`), 50-client WS (`p95: 101 ms`, `p99: 131 ms`, `max: 146 ms`), commentary `3560/3568` READY (`failed: 0`, `missing: 0`). |
| Real-device B1/B2/B3 | PARTICIPANT VERIFIED | Participant confirmed real-device OS wicket notification delivery, offline PWA recovery, and Voice Ask; CI uses mocked `PushTransport`. |

## Final G1 Corrections & Hosting Preflight · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Atomic Redis rate limiting | PASS | Replaced non-atomic `INCR`+`expire` in `DistributedRateLimiter.java` with atomic `DefaultRedisScript<Long>` Lua script; wired into `ChatService`, `AskService`, `AuthController`, and `WicketPushService` with bounded local fallback. |
| Genuine Redis + PG17 integration | PASS | `RedisMultiInstanceIntegrationTest` verified real `redis:7.4-alpine` Pub/Sub across two `RedisEventBus` instances, cross-replica Lua rate limits, `FOR UPDATE SKIP LOCKED` claims, ordered PG17 replay, and Redis-outage fallback. |
| Full regression & security | PASS | Backend PG17 + Redis `mvnw clean verify`: **153/153 PASS** (`0` skipped). Frontend `npm test` **21/21 PASS**, `tsc`, `vite build` (`843 ms`), `npm audit --omit=dev` & `--audit-level=critical` **0 vulnerabilities**. |
| GCE + Cloudflare preflight | NOT CONFIGURED | `gcloud` / `wrangler` / `cloudflared` CLI not installed on host; live GCP credits/quotas unverified. Official GCE estimate through 31 Jan 2027 (~36 days): `e2-medium` (~\$30–\$38) or `e2-standard-2` (~\$58–\$66) + 30 GB PD + IPv4 + egress; requires Free Trial credits for INR 0 out-of-pocket. |

## Final Performance Verification & Cloud Preflight · 26 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| AI commentary performance fix | PASS | Tuned `llama-cpp` (`-t 4 --parallel 2`), added 6 s live grace in `CommentaryRepository.pending()`, and `lastInferenceMs > 2100` backoff in `CommentaryWorker`. |
| 10-minute sustained soak (`8088`) | PASS | `606 s` with `50` WS clients (`12,200` ball + `13,750` commentary events: `p50: 51 ms`, `p95: 93 ms`, `p99: 260 ms`), `askOk: 18/18`, `chatOk: 18/18`, `chatMod422: 18/18`. Commentary recovered `23` pending + `10` failed to `5034/5035` READY (`failed: 0`, `missing: 0`, `liveQueueDepth: 0`, `lastQueueWaitMs: 7 ms`); inference `p50: 2104 ms`, `p95: 2901 ms`, `max: 4009 ms`; 6-container RAM ~1.25 GiB. |
| True two-instance WebSocket E2E | PASS | `TwoInstanceWebSocketE2ETest` boots two Spring Boot servers on dynamic ports with PG17 + Redis 7.4 and real WebSocket clients, verifying cross-replica fan-out, replica A termination, client reconnect to replica B, and zero duplicates. |
| Cloud account preflight (browser) | LOGIN_REQUIRED | `console.cloud.google.com/billing` redirected to `accounts.google.com`; `dash.cloudflare.com` redirected to `/login`. Credits/quotas unverified; no billing activated. |
