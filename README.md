# Krikbuzz Live

[![CI](https://github.com/hamsanand610/krikbuzz-live/actions/workflows/ci.yml/badge.svg)](https://github.com/hamsanand610/krikbuzz-live/actions/workflows/ci.yml)

A mobile-first real-time cricket match centre with local AI commentary, grounded match Q&A, AI chat moderation, AI innings summaries, offline PWA scorecard, voice Q&A, and Web Push wicket alerts — built for the **AccioJob India AI Open · Round 2 · Full Stack Developer — Build** challenge (INR 0 budget).

**Live T20 match centre.** The homepage follows the continuous `demo` match from PostgreSQL over the [REST API and native WebSocket](docs/API_CONTRACT.md) without requiring sign-in. Explore the ball-by-ball feed, key moments, AI innings summaries, player scorecards, over-by-over insights, predictions, leaderboard, moderated fan chat, and grounded Ask the Match. Diagnostics remain at `/diagnostics` and `GET /api/health`. No public cloud deployment exists yet.

## Technology stack

- **Backend**: Java 25 LTS, Spring Boot 4.0.6, Spring Security (JWT Bearer + BCrypt), Flyway (12 migrations), `nl.martijndwars:web-push:5.1.2`
- **Database**: PostgreSQL 17 (isolated `pgdata` volume in Docker or local `.krikbuzz-local/pg17`)
- **Frontend**: React 19, TypeScript, Vite 8.3.8, self-hosted Fontsource fonts (`Barlow Condensed`, `Manrope`, `IBM Plex Mono`), Service Worker + IndexedDB PWA
- **Realtime**: Native WebSocket (`/ws?matchId=<id>&since=<seq>`) with ordered replay and cycle-aware recovery
- **Local AI**: `llama.cpp` server (`Qwen2.5-0.5B-Instruct-Q4_K_M`, GBNF grammar-constrained output + Java deterministic validation)

## Completed features

- **M1–M3**: JWT auth (`fan`/`admin` roles, revocation, logout), exact cricket scoring & continuous 2.5 s simulator rollover, native WebSocket fan-out & gap-free reconnect replay.
- **M4–M5**: Over-locked free points-only predictions (`0-5`, `6-10`, `11+`, 10/3 scoring), live leaderboard, rate-limited fan chat (5 msgs/10 s) with layered AI moderation (HTTP 422 rejection).
- **M6a–M6b & G2**: Non-blocking GBNF-constrained AI commentary per ball, deterministic-fact grounded **Ask the Match**, and 3-highlight **AI Innings Summary** (`AI_READY` + `VERIFIED_FALLBACK`).
- **M7 & Bonuses (B1–B3)**: Option D mobile-first light/dark UI, **B1** VAPID Web Push wicket alerts (`wicket_push_deliveries` retries & `404`/`410` cleanup), **B2** Offline PWA scorecard (build-time precache + atomic IndexedDB), **B3** Voice Ask the Match (`SpeechRecognition` + `SpeechSynthesis`).

## Architecture

```text
Browser / PWA (React 19 + SW + IndexedDB)
   │  HTTPS/HTTP (:8088 nginx) ──▶ /api/* & /ws (Upgrade)
   ▼
Spring Boot 4.0.6 (Java 25)
   ├── Scoring & Simulator (2.5s) ──▶ PostgreSQL 17 (Flyway V1..V12)
   ├── Native WebSocket Hub (/ws) ──▶ Fan-out balls, chat, commentary, summaries
   ├── Async AI Workers           ──▶ llama.cpp (:8091, internal network)
   └── Async Wicket Push Worker   ──▶ Web Push VAPID (FCM/Mozilla/Apple/WNS)
```

## Production Docker Compose

Copy `.env.prod.example` to `.env.prod` (gitignored), set strong `DB_PASSWORD`, `JWT_SECRET` (32+ bytes base64), `MODELS_DIR`, and persistent `VAPID_PUBLIC_KEY` / `VAPID_PRIVATE_KEY`, then run:

```powershell
docker compose -p krikbuzz-production-test --env-file .env.prod -f docker-compose.prod.yml up -d --build
```

Access locally at `http://127.0.0.1:8088/`.

## Known limitations & AI disclosure

- **G1 (Two instances / Redis Pub/Sub)**: Implemented and verified with 2 backend replicas (`backend-1`, `backend-2`), `redis:7.4-alpine` (`krikbuzz:events`), atomic Redis Lua rate limiting, `FOR UPDATE SKIP LOCKED` claims, and `nginx` `least_conn` load balancing; single-instance mode (`REDIS_ENABLED=false`) remains supported.
- **OS Push & Hardware Mic**: Real-device OS wicket notification delivery, offline PWA recovery, and Voice Ask were verified by the participant; CI uses mocked `PushTransport`.
- **AI Assistance Disclosure**: Initial architecture and T00–T09 baseline were built with **ChatGPT Codex**; T09.1 visual refinement, M5/M6a/M6b/G1/G2/B1–B3 implementation, Docker multi-instance hardening, CI automation, and verification were completed with **Gemini / Antigravity**. See [AI Usage](docs/AI_USAGE.md).

## Build and test

Use JDK 25 for the backend, and Windows x64, Node 22.22.1 and npm 10.9.4 for the frontend configuration. From the repository root in PowerShell, run `.\scripts\setup.ps1 -JdkHome $env:JAVA_HOME`. Supply the installed JDK 25 folder instead if `JAVA_HOME` is unset. The script temporarily selects that JDK, installs locked packages from npm with lifecycle scripts disabled, runs the client tests and production build, and invokes Maven verification. The two builds report failures independently. Health and unit tests run without credentials. See [PostgreSQL integration tests](docs/TEST_REPORT.md#t05) for the full suite.

- In `frontend/`, run `npm ci --ignore-scripts`, `npm test` and `npm run build`. The output is `dist/`. Vite 8.3.8 is pinned in the manifest and lockfile. Windows x64 is the verified build platform.
- In `backend/`, run `.\mvnw.cmd -B verify` on Windows or `./mvnw -B verify` on Unix. The launchers fetch Apache Maven Wrapper 3.3.4 over HTTPS with curl. The wrapper selects Maven 3.9.16. First use requires Maven Central. The output is `target/live-0.1.0-SNAPSHOT.jar`.

## Local authentication

The launcher uses a private JWT_SECRET environment override or generates a 32-byte random key encrypted with Windows DPAPI under the private runtime. For direct Java startup supply JWT_SECRET as standard Base64 of 32 random bytes. Never commit keys. See [API contracts](docs/API_CONTRACT.md).

To provision an administrator, sign up an account you control and independently verify its returned UUID. Run `.\scripts\provision-admin.ps1 -AccountId <uuid>` locally with the dedicated database online. Confirm the exact account and sign in again. Never promote based solely on a claimed email. No default administrator exists.

## Live match stream

Connect to `/ws?matchId=demo&since=0` through the backend or Vite. See the [protocol](docs/API_CONTRACT.md) and [test evidence](docs/TEST_REPORT.md#t07). From the root, `node scripts/test-websocket.mjs 8080` measures ten live deliveries across 50 connections against a running localhost simulator. Use an idle server with at least 50 available slots. The frontend uses one stream for all match views.

## Run locally on Windows

From the repository root use PowerShell and the prepared private runtime. Use the commands below separately.

| Command | Result |
| --- | --- |
| `.\scripts\dev-start.ps1` | Select JDK 25, verify or start PostgreSQL, start the Spring Boot JAR and Vite, check direct and proxied health, then open the browser. Use `-NoBrowser` to skip opening it. |
| `.\scripts\dev-restart.ps1` | Restart owned frontend and backend processes under one launcher lock, keeping PostgreSQL online. Verify health, an advancing demo cursor and the Vite proxy. |
| `.\scripts\dev-status.ps1` | Check the database, application connection, Flyway, local page and API proxy. |
| `.\scripts\dev-stop.ps1` | Request shutdown of launcher-owned processes in reverse order. Leave external processes alone. |

Use the printed frontend URL, normally [127.0.0.1:5173](http://127.0.0.1:5173/). Vite tries through 5182 if needed. The backend stays on 8080 and PostgreSQL on 55432. Repeated starts reuse running processes. Use dev-restart after backend changes. The backend runs a private copy of the executable JAR so Maven can replace its output. A missing or outdated JAR triggers offline Maven verification. Frontend edits use Vite's live updates.

The default runtime is `.krikbuzz-local/pg17` beside the repository. Override with `KRIKBUZZ_DEV_HOME` pointing to a private directory outside Git. Its `settings.json` contains `JdkHome`, `PostgresHome` and the cluster's `ClusterId` as strings. The launcher uses `PostgresHome/pgsql/bin` and the current Windows user's encrypted `PostgresHome/app.dpapi`. The active cluster lives in the runtime's `data` subdirectory. Keep the original stopped cluster and verified backup for recovery only. Never run the earlier launcher against the archived source.

The development host is loopback only. See [.env.example](.env.example) for setting names. The client calls the same-origin `/api` path. Use the [verification record](docs/TEST_REPORT.md) for evidence and limitations. Public deployment requires a complete local demo and subsequent approval.

## The match experience we plan to build

A fan follows the live score, loses connectivity for an over and reconnects. The feed should fill in each missed delivery in order and resume live updates. The fan can ask who scored the most runs and get an answer checked against the scorebook.

- Keep the `demo` match running across repeated innings and match cycles, with a delivery at least every three seconds.
- Target delivery to connected fans in under one second. Preserve the score path when the AI provider is slow.
- Support sign-up, role-based controls, free points-only predictions, rankings and moderated match chat.
- Generate commentary from actual deliveries. Answer questions using verified match data.
- Design for phones, keyboard users, assistive technology and unreliable connections.

## Planned implementation

A React and strict TypeScript client built with Vite will use REST for requests and a native WebSocket for live updates. A Java 25 Spring Boot application will own scoring, access control and persistence. PostgreSQL will hold the delivery history. A separate worker inside the application will handle AI calls.

Read the [architecture](ARCHITECTURE.md), [official interface](docs/API_CONTRACT.md) and [design direction](docs/DESIGN_SYSTEM.md).

## Roadmap

| Tasks | Milestone |
| --- | --- |
| T00–T03 | Scope, repository, environment and zero-cost feasibility |
| T04–T09 | Initialise the stack, deploy the health check, then add scoring, replay and authentication |
| T10–T16 | Design, live match experience, community features and AI |
| T17–T19 | Offline support, additional bonuses and optional scaling |
| T20–T26 | Integration, load and recovery checks, review, walkthrough and submission preparation |

See the [task tracker](docs/TASKS.md) for individual approvals and the [change history](docs/CHANGELOG.md) for recorded work.

## Verification plan

Test scoring and permissions with JUnit, Mockito and MockMvc. Exercise database constraints and recovery with Testcontainers. Use Vitest, React Testing Library and Playwright for user flows. Measure delivery latency, ordering and recovery with k6 and 50 simultaneous clients. Record outcomes in the [test report](docs/TEST_REPORT.md).

## Project records

- [Context](docs/PROJECT_CONTEXT.md) · [Requirements](docs/REQUIREMENTS.md) · [Traceability](docs/REQUIREMENTS_MATRIX.md)
- [Decisions](docs/DECISIONS.md) · [Risks](docs/RISKS.md) · [Security](docs/SECURITY.md)
- [Quality checks](docs/QUALITY_CHECKLIST.md) · [Task reports](docs/TASK_REPORTS.md) · [Walkthrough](docs/WALKTHROUGH.md)

## Limits and AI disclosure

The budget is INR 0. Continuous hosting, database capacity and AI quota for at least 28,800 daily deliveries remain unverified. Provider selection is pending. No credentials are needed to read these documents.

The individual participant uses ChatGPT Codex for engineering assistance and remains responsible for understanding the submission. See the [AI usage log](docs/AI_USAGE.md).
