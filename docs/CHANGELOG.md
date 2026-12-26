# Change history

## 2026-12-25 - T09

Replaced the diagnostic homepage with the live match centre. Added scorecards, player details, interactive charts, account dialogs, connection recovery and system-aware themes.

## 2026-12-25 - T08

Added persistent accounts, Bearer authentication, revocable sessions, admin provisioning, protected simulation and a frontend authentication service.

## 2026-12-25 - T07

Added native match sockets, ordered replay, a TypeScript recovery service and localhost performance checks.

## 2026-12-25 - T06

Added continuous demo scoring, committed delivery notifications and a lock-aware local restart command.

## 2026-12-25 - T05

Added Flyway cricket schema, demo XIs, T20 scoring, durable delivery ordering and two public read routes.

## 2026-12-25 · T04.2

- Added local start, status and stop scripts with graceful shutdown support. Verified a persistent PostgreSQL restore and restart.
- Recorded the local demonstration and deployment approval policy, feature review process and provisional design direction.

## 2026-12-24 · T04.1 integration

- Integrated Java 25 and pgJDBC 42.7.12, preserved the Vite 8.3.8 lockfile upgrade and configured the Mockito agent for tests.
- Added a [local integration check](../scripts/verify-integration.ps1) for PostgreSQL, Spring Boot and the Vite preview.

## 2026-12-24 · Java 25 runtime target

- Updated the backend compiler target and setup requirements from Java 21 to Java 25.
- Updated current engineering guidance and runtime documentation. The earlier T04 Java 21 test record remains historical.
- Patched PostgreSQL JDBC from 42.7.10 to 42.7.12 after two high-severity CVE findings.
- Verified main/test compilation and `clean verify` with JDK 25.0.2 and Maven 3.9.16 in offline mode; the post-fix CVE scan found no known issues among the supplied direct dependencies.

## 2026-12-24 · Application foundation

- Added the Java 21 backend, Maven Wrapper launchers, native PostgreSQL settings and public health route.
- Added the React client, strict TypeScript, Vite proxy, health tests and Windows setup script.
- Recorded [local evidence and outstanding verification](TEST_REPORT.md).

## 2026-12-24 · T01 initial foundation

- Created the public GitHub repository and prepared the local monorepo on `main`.
- Documented the proposed architecture, official contract, evaluation, traceability and delivery risks.
- Added environment examples, Git exclusions, formatting conventions and review guidance.

This checkpoint contains no application code or release. See [task reports](TASK_REPORTS.md) for verification boundaries.

## 2026-12-24 · T00 context

Reviewed the provided brief and recorded the approved direction and one-task workflow. No development files were created during T00.

## 2026-12-25 · T09.1

- Self-hosted Barlow Condensed (700/800), Manrope Variable, and IBM Plex Mono (400–600) WOFF2 assets via Fontsource with `font-display: swap`.
- Refined light (`#F5F6F2` / `#FFFFFF` / `#FF7024`) and dark (`#0D1513` / `#17211E` / `#202D28` / `#FF914D`) colour tokens, orange accents, and scoreboard typography.
- Upgraded player profile modal with initials avatar, crest, role pill, and batting/bowling stat grids; fixed singular/plural labels.
- Separated Insights chart legend from selected-over summary, added horizontal over-strip and 12-ball momentum scrolling, and docked the floating mini scoreboard below the sticky header on mobile to eliminate overlap.

## 2026-12-25 · T09.2

- Shifted primary UI theme from all-green to Sports Orange (`#FF5400` / `#FF6B1A`) + Obsidian (`#0A0A0C` / `#131417` / `#1B1D22`) while preserving `stadium.webp` green ground photography.
- Increased scoreboard (`Barlow Condensed` 800 split-weight) and heading typography scale, added contrasting Nixtio-style dark/orange KPI tiles in Player Profile, and added scoring-zone breakdown (Boundaries, Rotation 1–3s, Dot balls, Partnership) in Insights.
- Balanced 2×2 Insights cards and 20-over strip on desktop, and refined mobile floating mini-strip / notification spacing.

## 2026-12-25 · T09.3

- Applied the user-directed Charcoal Black (`#171717`), Forest Green (`#06110C`), Crimson Red (`#A31C1B`), and Neon Green (`#66E7A5`) palette across both light and dark modes, with a diagonal crimson hero accent over `stadium.webp`.

## 2026-12-25 · T09.4

- Replaced all green UI tokens with Obsidian Black (`#080808`), Chrome Silver (`#CBCBCA` borders and metallic sheen), and Laser Crimson Red (`#D41514`), plus monochrome stadium hero with a diagonal crimson rim light.
- Upgraded display and UI typography to self-hosted `Chakra Petch` (600/700), `Space Grotesk Variable`, and `IBM Plex Mono` (400–600).

## 2026-12-25 · T09.5

- Added a spinning SVG cricket ball in the `LIVE` indicator and loading skeleton, an active-striker bat icon, and reduced-motion-safe event micro-animations for sixes, fours, and wickets.
- Updated Insights chart wicket markers and legend to crisp white balls with crimson rings (`#FFFFFF` + `#D41514`) for clear separation from the crimson series.

## 2026-12-25 · T09.6

- Added 3D-shaded SVG cricket icons (`Ball3D`, `Bat3D`, `Stumps3D`) with flying-bail wicket animations and 4/6 cracker starburst effects on `Last six` chips.
- Enhanced delivery descriptions with natural Cricbuzz-style factual phrasing, End-of-Over summary dividers in the live feed, a Partnership pill in `At the crease`, and Fall of Wickets chips in `Scorecard`.

## 2026-12-25 · T09.7

- Lightened the hero diagonal crimson accent and added a glassy hover sheen across the hero scoreboard, panels, stat tiles, FoW chips, and over-strip buttons.
- Replaced Insights wicket dots with 3D-shaded white cricket balls featuring crimson seams (`WhiteBall3D` + SVG `whiteCricketBall`).

## 2026-12-25 · T09.8

- Added `Playing XI` (team switcher, 11-player squad grid with role, active on-crease/bowling badges, live stats, and player profile drill-down) and `Series & News` (live match banner, match run/wicket leaders, scheduled Coastal T20 Trophy fixtures, and editorial briefs) in `Hub.tsx`.
- Expanded navigation to 5 responsive tabs (`Match Centre`, `Scorecard`, `Insights`, `Playing XI`, `Series & News`) with compact labels on mobile.

## 2026-12-25 · M4 Predictions & Leaderboard

- Added Flyway `V5__predictions.sql`, `Predictions.java`, and `PredictionController.java` implementing `POST /api/matches/{id}/predictions` (`0-5`, `6-10`, `11+`, locked once over starts, 1 per fan per over), automatic post-over scoring (`10` exact, `3` adjacent), `GET /api/matches/{id}/predictions/mine`, and `GET /api/matches/{id}/leaderboard`.
- Added `PredictionsPanel.tsx` in the Match Centre sidebar with bucket buttons, user picks, and live leaderboard.

## 2026-12-25 · M5 Fan Chat, Rate Limiting & Moderation

- Added Flyway `V6__chat.sql`, `CommittedChat.java`, `ChatModeration.java` (policy filter + optional Gemini classifier), `ChatService.java` (5 msgs / 10s rate limiter, HTTP 422 moderation rejection), and `ChatController.java` (`GET/POST /api/matches/{id}/chat`).
- Extended `MatchSocket.java` and `matchStream.ts` to broadcast approved chat messages over `/ws` after ball replay without affecting `ball` sequence ordering.
- Added `ChatPanel.tsx` in the Match Centre sidebar.

## M1–M5 regression fixes

- Coupled over settlement to delivery commit, excluded unplayed overs and removed writes from ranking reads.
- Required explicit model approval, isolated moderation from storage, bounded socket queues and retained active users' rate windows.
- Merged live chat with reconnect history without replacing newer messages. Preserved existing styling.

## 2026-12-25 · M6a Real-Time AI Commentary

- Added `AiProvider`, `LlamaCppProvider`, `CommentaryRepository` (`V7__commentary.sql`), `CommentaryService` (factual validation & hallucination rejection), `CommentaryWorker` (bounded async queue + restart recovery), and `CommentaryController` (`GET /api/matches/{id}/commentary`).
- Broadcasted `commentary` events over `/ws` via `CommittedCommentary` and integrated AI commentary lines into `Feed.tsx` (`useMatch.ts`, `matchStream.ts`).
- Integrated `llama-server.exe` (`127.0.0.1:8091`, `Qwen2.5-0.5B-Instruct-Q4_K_M`) into `dev-start.ps1` and `dev-stop.ps1` with PID ownership checks.

## 2026-12-25 · M6a.1 Commentary Correctness & Recovery

- Fixed `CommentaryService` over notation (`0.1..0.6` matching `model.ts`), switched `LlamaCppProvider` to 1-shot greedy decoding (`temperature: 0.0`, `stop`, `repeat_penalty: 1.15`), and expanded validation to reject written number-word mismatches, repeated bigrams/participant names, and fabricated context.
- Added Flyway `V8__commentary_recovery.sql` (`next_retry_at`, `last_error`), bounded exponential backoff + 60s `FAILED` recovery, `inFlight` deduplication, `GET /api/matches/{id}/commentary/status`, and startup `auditAndRepair`.

## 2026-12-26 · M6a.2 Fact-Constrained GBNF Commentary

- Added `CommentaryGrammar.java` for per-delivery GBNF-constrained `llama.cpp` generation distinguishing batter runs, wide, no-ball, bye, leg-bye, dot, 4, 6, and dismissals (`BOWLED`/`CAUGHT`/`LBW`).
- Separated `liveQueue` (`liveWorker`) from `repairQueue` (`repairWorker`) with live-priority yielding, removed the 250-row backfill cap, and added explicit `missing` counts to `/commentary/status`.
- Fixed `Stop-Owned llama` in `dev-common.ps1` to stop the verified `llama-server` PID directly instead of waiting on a signal file.

## 2026-12-26 · M6a.3 Live Commentary Performance & Factual Grammar

- Switched `CommentaryWorker.onDelivery` from `@TransactionalEventListener` to `@EventListener` (fixing post-transaction event skips) and added `Semaphore(1, true)` + live-priority repair pausing + `lastQueueWaitMs`/`lastInferenceMs` metrics.
- Removed unsupported physical action verbs (`drives`, `punches`, `defends`, `leaves`, `oversteps`, etc.) from `CommentaryGrammar.java` and shortened `LlamaCppProvider` prompt.
- Ordered `CommentaryRepository.pending` by `next_retry_at ASC, seq DESC` for fair retry scheduling.

## 2026-12-26 · M6b Ask the Match & Runtime Status

- Implemented `AskService.java` (deterministic Java intent resolution & fact calculation, prompt-injection guard, rate limiting 10 req/10s, LLM phrasing via `AiProvider.answerQuestion`, and strict numerical validation) and `AskController.java` (`POST /api/matches/{id}/ask`).
- Added `AskPanel.tsx` in the Match Centre sidebar with suggested question chips, conversational history, typing indicator, and verified-snapshot labels.
- Added `Llama.cpp on 8091` health reporting to `scripts/dev-status.ps1`.

## 2026-12-26 · M6b.1 Critical Grounding Fix

- Added `AskGrammar.java` for GBNF-constrained `llama.cpp` answer phrasing that locks verified `coreFact` strings and permits only neutral lead-in prefixes.
- Updated `AiProvider.answerQuestion` and `LlamaCppProvider.answerQuestion` to pass the generated GBNF grammar to `/v1/chat/completions` (`temperature: 0.25`, `max_tokens: 96`, 4 s timeout).
- Rebuilt `AskService.java` with typed `MatchScope`, `InningsScope`, `Intent`, `RequestedStat`, `QuestionPlan`, and `ResolvedFact`: named player resolution runs before aggregate team stats, specific extras (`WIDE`, `NO_BALL`, `BYE`, `LEG_BYE`) are counted separately, unsupported historical/external/future questions are refused, semantic validation checks core fact/negation/numbers/required tokens, and provider outages return an honest `[Verified match data] ` fallback.
- Updated `AskServiceTest.java` and added `AskGroundTruthTest.java` (105 automated cases covering the three confirmed M6b defects, player-vs-team stats, extras, ties, zero values, ambiguity, unsupported queries, prompt injection, semantic validation, and outage fallback).

## 2026-12-26 · M5 Final AI Moderation & M6b Team-Scope Fix

- Fixed `AskService.java` to resolve `matchedTeamName` dynamically from `ctx.innings()` and apply team-specific scoping across boundaries, extras, score, run rate, top scorer, and top bowler (using `"in this match"` when no team is named). Added `teamScopeFiltersBothTeamsAcrossBothInnings()` in `AskGroundTruthTest.java`.
- Added `AiProvider.moderateMessage` and `LlamaCppProvider.moderateMessage` using a few-shot `SAFE`/`ABUSE` GBNF grammar mapped strictly to `ALLOW`/`BLOCK` (eliminating the zero-shot 51% `BLOCK` bias measured in benchmarking).
- Updated `ChatModeration.java` to run a layered pipeline: Unicode NFKC + zero-width stripping, deterministic EN/Tamil/Tanglish abuse filtering, genuine local `llama.cpp` classification, bounded concurrency, and fail-closed `503 Unavailable` on outage/malformed output.
- Updated `ChatModerationTest.java` and stubbed `Unavailable` in `SocketIntegrationTest.java` for deterministic testing even when `llama-server` is running locally.

## 2026-12-26 · Final Mandatory Corrections & Production Readiness

- Fixed `AskService.java` to resolve teams from the complete match roster (`ctx.innings()` ∪ `ctx.players()`), return accurate yet-to-bat responses without substituting the current batting team, preserve valid fielding-team bowling stats, and reject external/unknown teams in `UNSUPPORTED_SCOPE`.
- Refined `LlamaCppProvider.java` moderation few-shot examples with cricket `"death overs"` context and broadened generic Tamil/Tanglish threat/insult stems in `ChatModeration.java` (fresh 40-case benchmark: **97.5%** layered, **0** `"death"` false positives).
- Added production-ready `backend/Dockerfile`, `frontend/Dockerfile`, `frontend/nginx.conf`, `docker-compose.prod.yml`, `.dockerignore` files, `.env.prod.example`, and `docs/DEPLOYMENT.md` with verified free-hosting comparison.

## 2026-12-26 · Critical Production Docker Fixes

- Fixed `docker-compose.prod.yml` environment bindings to match actual Spring properties (`JWT_SECRET`, `SERVER_ADDRESS=0.0.0.0` container-only, `SPRING_PROFILES_ACTIVE=prod`, `KRIKBUZZ_SIMULATOR_ENABLED`, `SERVER_FORWARD_HEADERS_STRATEGY=framework`), added backend `curl` healthcheck, and bound frontend port to `${BIND_ADDR:-127.0.0.1}:${PUBLIC_PORT:-8088}:8080`.
- Added `!.env.prod.example` to `.gitignore` and tracked `.env.prod.example` (placeholders only; `.env.prod` stays ignored).
- Documented HTTPS/WSS reverse proxy, ARM64 manifests, backup, recovery, and rollback in `docs/DEPLOYMENT.md`.

## 2026-12-26 · Final Mandatory AI Reliability

- Fixed `CommentaryWorker.java` starvation bug (`lastInferenceMs.get() > 1400`) with fair live-priority scheduling + guaranteed repair turn after 2 consecutive live deliveries, and increased repair poll batch to 12 / backfill 250.
- Increased `LlamaCppProvider.java` commentary `max_tokens` (`28 -> 48`) to eliminate mid-sentence GBNF truncation on extras/wickets, and added a 3-failure/10 s bounded circuit breaker.
- Improved `AskGrammar.java` neutral phrasing variation (and matched `AskService.isSemanticallyValid` dot handling) while locking verified match facts.

## 2026-12-26 · T17 Offline Scorecard PWA (B2)

- Added `frontend/public/manifest.webmanifest`, `frontend/public/sw.js` (versioned shell/asset caches, network-only `/api/*`, ignores `/ws`, `SKIP_WAITING` updates), and original branded PNG icons (`192`, `512`, `maskable-512`, `apple-touch-icon`).
- Added `frontend/src/features/offline/scorecardCache.ts` (IndexedDB public-only snapshot cache with stale-write guard, bounded history/commentary, relative age formatter), `useInstallPrompt.ts` (SW registration + dismissible `beforeinstallprompt`), and `scorecardCache.test.mjs`.
- Wired IndexedDB hydration/persistence, amber offline indicator (`Offline · Last updated …`), and dismissible install prompt into `useMatch.ts`, `App.tsx`, `index.html`, `main.tsx`, and `base.css`.
- Configured `frontend/nginx.conf` for `application/manifest+json` MIME type and `sw.js` `no-cache` + `Service-Worker-Allowed: /`.

## 2026-12-26 · T17.1 Offline PWA Correctness

- Added `krikbuzzPrecachePlugin()` in `frontend/vite.config.ts` to generate a SHA-256 versioned cache name and inject all emitted `dist/` assets (JS, CSS, WOFF2 fonts, icons, SVGs, stadium image, HTML, manifest) into `dist/sw.js` at build time with zero hardcoded filenames.
- Updated `frontend/public/sw.js` to delete only obsolete `krikbuzz-*` caches during `activate`.
- Updated `frontend/src/features/offline/scorecardCache.ts` to perform stale-snapshot comparison and replacement atomically inside one `readwrite` IndexedDB transaction.
- Updated `frontend/src/features/ask/AskPanel.tsx` to disable question controls offline with an accessible status explanation.

## 2026-12-26 · G2 AI Innings Summary & CSP Fix

- Moved inline theme script from `frontend/index.html` into `frontend/public/theme.js` (precached automatically), eliminating the `script-src 'self'` CSP console error without enabling `unsafe-inline`.
- Added Flyway migration `V9__innings_summaries.sql`, `InningsSummaryService.java` (async `@EventListener` + scheduled recovery, deterministic 3 distinct highlights, `AskGrammar` LLM call, honest `verified` fallback), `InningsSummaryController.java` (`GET /api/matches/{id}/summaries` and `/{innings}`), `SecurityConfiguration` permit rules, and `InningsSummaryServiceTest.java`.
- Added `AI Summary` tab in `Feed.tsx` backed by `SummaryPanel.tsx` and CSS styles in `base.css`.

## 2026-12-26 · G2.1 Genuine AI Summary Correction & Commentary Fix

- Added `V10__innings_summaries_v2.sql` (`narrative`, `PENDING_AI`/`RETRY_PENDING`/`AI_READY`/`VERIFIED_FALLBACK`), `CommittedSummary.java`, `MatchLedger.askContextForCycle`, and `AskGrammar.forInningsNarrative`.
- Updated `InningsSummaryService.java` to persist validated LLM narratives separately, handle tied productive overs, retry `VERIFIED_FALLBACK` rows when inference is available, and broadcast `CommittedSummary` over WebSocket.
- Updated `MatchSocket.java`, `matchStream.ts`, `scorecardCache.ts`, `useMatch.ts`, `Feed.tsx`, `App.tsx`, `SummaryPanel.tsx`, and `base.css` for live WS summary updates, cycle-scoped IndexedDB caching, and `.summary-narrative` rendering.
- Fixed `CommentaryService.hasUnexpectedRepeatedNameToken` for shared player name tokens (`Devi Kiran` vs `Kiran Malar`), increased `LlamaCppProvider.answerQuestion` timeout to 10 s, and added `summary` to `scripts/test-websocket.mjs`.

## 2026-12-26 · B3 Voice Ask the Match

- Added `frontend/src/features/ask/useVoiceAsk.ts` (Web Speech API `SpeechRecognition`/`webkitSpeechRecognition` with `en-IN` default, 15 s max listen timer, error mapping, offline guard, and `speechSynthesis` cricket score pronunciation) and `voiceAsk.test.mjs`.
- Updated `frontend/src/features/ask/AskPanel.tsx` and `frontend/src/styles/base.css` with 44px+ `.voice-mic` and `.voice-tts` SVG controls, listening waveform bar, reduced-motion support, and privacy notice.

## 2026-12-26 · B1 Wicket Push Notifications & Commentary Queue Fix

- Added `nl.martijndwars:web-push:5.1.2` (+ `bcprov-jdk18on`, `httpcore`, `jose4j`) to `backend/pom.xml`, Flyway migration `V11__push_subscriptions.sql`, `WicketPushService.java`, `PushController.java`, `SecurityConfiguration.java` permit/CSRF rules, and `WicketPushServiceTest.java`.
- Fixed `CommentaryWorker.java` repair loop to pause historical backfill whenever `liveQueue` is non-empty, `liveBusy` is true, or `lastLiveAt` was within 1000 ms (with bounded starvation guard), eliminating live queue starvation.
- Updated `frontend/public/sw.js` with `push` and `notificationclick` handlers; added `pushHelpers.ts`, `useWicketPush.ts`, `pushHelpers.test.mjs`, and `.push-bell` opt-in control in `App.tsx` and `base.css`.

## 2026-12-26 · Final Production Recovery

- Added `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`, and `VAPID_SUBJECT` environment mappings to `docker-compose.prod.yml` and `.env.prod.example` for persistent Web Push credentials across container restarts.
- Restored Docker Desktop (`D:` disk space recovery without data reset) and `krikbuzz-production-test` on `127.0.0.1:8088`.

## 2026-12-26 · Pre-Release Audit, Wicket Push Lifecycle & CI

- Added Flyway `V12__wicket_push_deliveries.sql` and refactored `WicketPushService.java` with `PushTransport`, per-subscriber delivery state tracking, bounded async retries, and `WicketPushServiceTest.java` coverage.
- Added `OfficialContractIntegrationTest.java` covering all 10 official HTTP endpoints and PG17 persistence; raised `LlamaCppProvider` commentary `max_tokens` to `64` and added `NO_BALL` + batter run test in `CommentaryServiceTest.java`.
- Added `.github/workflows/ci.yml` (`frontend`, `backend`, `security-and-docker`) and updated `README.md`, `docs/REQUIREMENTS_MATRIX.md`, `docs/AI_USAGE.md`, and `docs/TEST_REPORT.md`.

## 2026-12-26 · G1 Redis Multi-Instance Scaling & Grammar Fixes

- Added `spring-boot-starter-data-redis`, `RedisEventBus.java` (post-commit Pub/Sub across replicas), `DistributedRateLimiter.java`, and `MatchSocket` remote handlers (preserving single-instance `REDIS_ENABLED=false` mode).
- Added `FOR UPDATE SKIP LOCKED` atomic claims in `CommentaryRepository.pending()`, `InningsSummaryService.recoverCompletedInnings()`, and `WicketPushService.retryPendingDeliveries()`.
- Updated `docker-compose.prod.yml`, `frontend/nginx.conf` (`least_conn` upstream across `backend-1` and `backend-2`), `.env.example`, `.env.prod.example`, and `.github/workflows/ci.yml` (`redis:7.4-alpine` service).
- Fixed singular/plural unit formatting (`1 four`, `1 six`, `1 ball`, `1 run`) in `InningsSummaryService.java` and `AskService.java`.

## 2026-12-26 · Final G1 Corrections & Hosting Preflight

- Replaced `DistributedRateLimiter` `INCR`+`expire` with an atomic Redis Lua `DefaultRedisScript<Long>` and wired it into `AskService`, `AuthController`, and `WicketPushService` (in addition to `ChatService`).
- Added `RedisMultiInstanceIntegrationTest.java` (genuine `redis:7.4-alpine` + PostgreSQL 17) and enabled `KRIKBUZZ_TEST_REDIS: "true"` in `.github/workflows/ci.yml`.
- Updated `README.md` and `ARCHITECTURE.md` to remove obsolete G1 "not implemented / future work" statements.

## 2026-12-26 · AI Performance Tuning & Two-Instance WebSocket E2E

- Tuned `llama-cpp` in `docker-compose.prod.yml` (`-t 4 --parallel 2`), added 6 s live-delivery protection in `CommentaryRepository.pending()`, and added `lastInferenceMs > 2100` repair backoff in `CommentaryWorker.java`.
- Fixed `RedisEventBus` Jackson 3 `JsonNode` chat payload dispatch and added `TwoInstanceWebSocketE2ETest.java` verifying two live Spring Boot Tomcat instances with real WebSocket clients, Redis Pub/Sub, and replica failover.
