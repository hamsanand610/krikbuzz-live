# AI assistance log

| Task | Assistance | Verification boundary |
| --- | --- | --- |
| T00 | ChatGPT Codex reviewed the supplied brief, summarised the proposed architecture and identified feasibility questions | Context only. No application implementation |
| T01 | ChatGPT Codex inspected the workspace, created the public repository, prepared documentation, configuration examples and a review template, and assisted with local verification | See [test report](TEST_REPORT.md) for checks. No runtime AI integration or hosting evaluation |
| T04 | Codex created the backend, client, configuration, setup script and tests and reviewed the changes | Local frontend build and full Maven verify pass; database-backed startup and deployment remain pending |
| Java runtime maintenance | Codex reviewed the Java 25 target, ran the Maven checks, scanned direct dependencies, and updated pgJDBC after two high-severity findings | JDK 25.0.2 offline `clean verify` passed; 3/3 tests passed; post-fix dependency scan reported no known CVEs |
| T04.1 | Codex reviewed and integrated the runtime and frontend upgrades, configured the test agent and verified the local stack | Database verification used a project snapshot. Browser rendering remains open. |
| T04.2 | Codex prepared a verified PostgreSQL restore, launchers, local shutdown handling and policy records | Verified persistence and HTTP internally. Interactive browser and fresh audit unavailable |
| T05 | Codex implemented SQL, scoring, read APIs and tests | Checked PostgreSQL concurrency, recovery and contracts locally. No live simulator |
| T06 | Codex implemented scheduling and local restart | Verified isolated PostgreSQL contention, rollover and JVM restart |
| T07 | Codex implemented native sockets, recovery and tests | Found concurrent roster connection contention and retested on loopback |
| T08 | Codex implemented JWT authentication, role enforcement and client services | Reviewed isolated account, token and role tests and prior regressions |
| T09 | Codex implemented responsive React views, vectors and tests. OpenAI generated the stadium asset | Inspected localhost and compared actual data with score displays. No AI commentary or community features enabled |

The participant owns the submission and must understand every submitted line. Future entries should state the task, material assistance, review performed and unresolved limitations. Exclude credentials and private prompts.
| T09.1 | Gemini (Hydrogen) continued from ChatGPT Codex baseline (`b6ecf7f`) to bundle Fontsource WOFF2 fonts, refine Option D light/dark tokens, upgrade scoreboard/profiles/insights, and fix mobile overlap and touch targets | Verified `npm test` (12/12), `npm run build`, `npm audit --omit=dev` (0 vulnerabilities), and live browser inspection across desktop/mobile light & dark themes; no backend or AI features modified |

## M1–M5 review

Codex reviewed transactions, moderation, socket fan-out and client recovery and added regression tests. The chat integration fixture overrides approval for one fixed test message. It does not verify any external model.
| M6a | Implemented `AiProvider` / `LlamaCppProvider` async commentary pipeline with `Qwen2.5-0.5B-Instruct-Q4_K_M` (`llama.cpp` b13712), strict fact validation, `/ws` broadcast, and UI integration | Verified `npm test` (13/13), `vite build`, `npm audit` (0 vulns), backend unit tests, and 50-client WebSocket test (`p95 49 ms`, `p99 56 ms`, `max 61 ms`) under active AI generation |
| M6b | Implemented `AskService` / `AskController` (`POST /api/matches/{id}/ask`) with deterministic Java fact lookup, `LlamaCppProvider` phrasing, number-grounding validation, and `AskPanel.tsx` UI | Verified 50-question suite (`32/35` supported, `10/10` unsupported refused, `5/5` injection refused, 0 invented numbers), `npm test` (13/13), `vite build`, and 50-client WS (`p95 33 ms`) |
| T17–B3 | Gemini / Antigravity implemented T17/T17.1 Offline PWA, G2/G2.1 AI Innings Summary, B3 Voice Ask, B1 VAPID Web Push + `wicket_push_deliveries` retry lifecycle, `CommentaryWorker` queue starvation fix, `.github/workflows/ci.yml`, and `OfficialContractIntegrationTest` | Verified PG17 full suite (`mvnw clean verify`), `npm test` (21/21), `tsc --noEmit`, `npm audit --omit=dev` (0 vulns), 50-client WS on `8088`, and Docker `krikbuzz-production-test` health; real OS-level push arrival remains unconfirmed |
