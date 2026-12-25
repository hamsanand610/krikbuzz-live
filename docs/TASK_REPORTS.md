# Task reports

## T04.2 · Persistent localhost · 25 December 2026 · PARTIAL

**Scope.** Added the development scripts, a local Spring shutdown component, a Vite launcher and tracked operating policies. No simulator, product UI or deployment work.

**A–D.** Preserved the API, architecture and M1–M7 scope. Used loopback listeners, encrypted credential storage, a restricted external runtime and process ownership checks. No dependency changes.

**E–H.** [Evidence](TEST_REPORT.md) covers restore integrity, startup, duplicate prevention, port conflict, clean restart, persistence, proxy and regression checks. Browser isolation and offline advisory access remain limitations. No performance claims. INR 0.

**I–J.** Reviewed tracked files, exclusions and the [walkthrough](WALKTHROUGH.md). Keep the backup and original offline. T03 remains outstanding. A host terminal is required to leave localhost available for inspection.

## T04.1 · Local foundation integration · 24 December 2026

**Objective and scope.** Integrate the approved Java 25 branch and Vite security update. Verify Spring Boot against the project database and check the frontend proxy. T03 hosting and AI feasibility remain outstanding.

**A–D · Requirements, security and architecture.** No changes to the HTTP or socket contract or to feature scope. The application keeps credentials in the backend environment. The verification script checks the dedicated target, excludes database passwords from Vite and binds the test servers to loopback. Maven loads Mockito only for tests.

**E–H · Results and cost.** Both builds and nine tests passed. The [verification log](TEST_REPORT.md) records the isolated database copy, direct and proxied responses, JDK warnings and browser limitation. No performance benchmark or paid service. INR 0.

**I–J · Git and walkthrough.** Fast-forwarded main to 954e72c without rewriting history. Preserved the pending frontend manifest and lockfile. The checkpoint includes both files, test JVM configuration, the integration script and project records. See [walkthrough](WALKTHROUGH.md). Confirm publication independently of local verification.

## Java 25 runtime and JDBC security update · 24 December 2026 · COMPLETE

**Objective and scope.** Upgrade the backend compiler/runtime target from Java 21 to Java 25 LTS, as explicitly authorized. Keep the Maven/Spring Boot versions, application behavior and T04 status unchanged. The required dependency advisory check also found a vulnerable PostgreSQL JDBC version; pin it to patched 42.7.12.

**Affected requirements and contract.** Reviewed [requirements](REQUIREMENTS.md) and the [API contract](API_CONTRACT.md). No functional acceptance condition, HTTP route, WebSocket shape, or Java source changed.

**A–D · Requirements, security, code and architecture.** Set the compiler target and local JDK guard to Java 25 and aligned current project guidance. The advisory scan found two high-severity issues in `org.postgresql:postgresql:42.7.10` (CVE-2026-42198 and CVE-2026-54291); explicitly pinned 42.7.12, the patched version. The post-fix scan found no known CVEs among the ten supplied direct dependencies. No credentials or security controls changed.

**E–H · Verification, reliability, UI and cost.** With JDK 25.0.2 and cached Maven 3.9.16, offline `clean test-compile`, `clean test` and `clean verify` succeeded. The test suite passed 3/3 with no failures, errors or skips. No JaCoCo plugin is configured, so no coverage percentage was produced. No UI, performance or live-service behavior changed. No downloads or paid resources were used. See the [test report](TEST_REPORT.md).

**I–J · Git, documentation and walkthrough.** Updated task status, decision, changelog, verification evidence, AI usage and walkthrough. Work is on `appmod/java-upgrade-20261224144531`; the task commit is recorded in repository history. No push, publication or deployment was performed.

**Findings and residual risks.** JDK 21 is not installed, so the optional pre-upgrade baseline was skipped; historical T04 evidence is retained separately. Mockito reports a non-failing dynamic-agent warning that may require test configuration in a future JDK. Database-backed startup, performance and deployment remain outside this task.

**Reusable quality record.** Requirements and API contract: PASS, unchanged. Security: PASS, two driver CVEs fixed and post-scan clean. Code quality and architecture: PASS, focused build configuration update only. Automated and regression tests: PASS, 3/3 on exact JDK 25.0.2; Java 21 baseline SKIPPED because its JDK is unavailable. Performance and UI: N/A, unaffected. Cost: PASS, INR 0. Documentation and walkthrough: PASS. Git: reviewed and committed on the task branch; not published. Final status: COMPLETE.

## T04 · Development foundation · PARTIAL

**Objective and scope.** Implement the client, server, database configuration and local health portion of T06 under the planning approval. T01 publication and workspace verification closed at `5ae2462`. T03 and deployment remain outstanding.

**Files changed.** Added `backend/`, `frontend/`, `scripts/setup.ps1` and line-ending rules. Updated the environment example, exclusions, architecture, README and project records.

**A–D · Requirements, security, code and architecture.** The official health response is unchanged. M1, M3 and M7 gain supporting infrastructure only. Security denies other routes. The controller is independent of persistence. The client separates API validation, status presentation and shared configuration. Credentials are process settings.

**E–H · Verification, reliability, UI and cost.** See [test evidence](TEST_REPORT.md). Six client checks, three backend contract tests and the local proxy smoke test passed. A follow-up Java 25 run also passed full Maven `clean verify`. The client bounds requests to five seconds and supports retry. The browser test timed out. No performance measurement, hosting or paid service. INR 0.

**I–J · Git, documentation and walkthrough.** One local implementation checkpoint. Reviewed the staged changes and [walkthrough](WALKTHROUGH.md). No publication. Database-backed application startup, browser verification, hosting and load testing remain open.

## T00 · Complete

The participant approved the reviewed context, architecture direction and single-task workflow. No application commands or implementation were required.

## T01 · Initial commit checkpoint

**Objective and scope.** Establish the public repository, engineering rules and traceability. The scope covers six root files, fifteen documents under `docs/` and the pull request template. No frontend, backend or deployment work.

**Affected requirements.** M1–M7 including M6a and M6b, G1–G2 and B1–B3 are documented only. The [matrix](REQUIREMENTS_MATRIX.md) records no completed application features.

**Environment findings.** The requested development folder was empty and outside the session's writable roots. Local preparation used a separate writable working copy. The command line could not resolve GitHub. The signed-in GitHub web interface confirmed the owner and name availability and created the public repository. A repository-local GitHub no-reply identity protects the personal address without changing global configuration.

**Reviews and evidence.** Requirements, API, documentation, configuration quality and local security checks passed within the scope in the [verification log](TEST_REPORT.md). The proposed [architecture](../ARCHITECTURE.md) keeps durable scoring, replay and asynchronous AI separate. No application code or dependencies were introduced. Cost review found no paid resources activated. Functional application, regression, performance and UI checks are N/A because there is no application. See [risks](RISKS.md) and [five walkthrough questions](WALKTHROUGH.md).

**Status at this checkpoint — PARTIAL.** The initial commit cannot itself attest to its subsequent push. Verify the remote hash, branch, rendered README, file inventory, local working tree and requested folder placement before closing T01. T02 remains pending.

## T05 - Complete locally

- Objective and scope: persist T20 scoring and expose read-only snapshots and replay. M2 and M3 remain partial pending continuous delivery and native sockets.
- Files changed: backend scoring package, SecurityConfiguration, Flyway V1/V2, ScoreTest, LedgerIntegrationTest, README, architecture and engineering records.
- Requirements and API: demo, two XIs, both match GETs and health checked against the contract.
- Security: bound SQL, input constraints, stateless GET allowlist and denied administrative write. No dependency changes. Fresh advisory lookup unavailable offline.
- Code quality and architecture: separate rules, transactional ledger and controller. Recovery checks recorded participants against reconstructed state.
- Automated and regression testing: [13 checks and packaging passed](TEST_REPORT.md#t05). Fixed replay assertion and isolated build output after JAR lock.
- Performance and residual risks: indexed cursor reads and per-match locking. Reconnect memory needs measurement before sustained simulation. No load claims.
- UI and accessibility: N/A, backend only. Cost: INR 0. No deployment.
- Documentation and Git: updated matrix, API, rules, decisions, risks and [two walkthrough answers](WALKTHROUGH.md). Local checkpoint planned as `feat: persist sequenced T20 scoring and expose match replay`.

## T06 - Complete locally

- Objective, scope and requirements: continuous M2 demo, M3 committed event preparation and reliable local restart. No HTTP contract changes, public controls, AI calls or sockets.
- Files and architecture: V3 deadline, MatchLedger, DemoSimulator, DemoOutcomes, CommittedDelivery, LocalShutdown, LedgerIntegrationTest and development scripts. One database transaction claims and records each due delivery. Event publication follows commit.
- Security and quality: reviewed scoped ownership, loopback access, locked output protection, bounded transactions and safe scoring inputs. No dependency changes. Fresh advisory checks blocked by registry connectivity.
- Testing, regressions and performance: [21 checks and isolated restart](TEST_REPORT.md#t06) passed. Extended load remains unmeasured. UI accessibility N/A, no interface changes. INR 0.
- Findings and fixes: Maven previously wrote to the running JAR before rename failed. Earlier logs show some graceful stops but do not establish why one JVM hung. Separate runtime copy, explicit local JVM exit after context close, lock checks and relative logging address these risks. Shutdown timeouts still fail safely.
- Documentation and Git: updated matrix, decisions, risks, setup, AI usage and [walkthrough](WALKTHROUGH.md). Local checkpoint planned as `feat: continuously simulate demo deliveries and restart local services safely`.

## T07 - Complete locally

- Objective and scope: M3 native read-only sockets, ordered replay, TypeScript recovery, Vite proxy and real connection tests. Existing REST contracts retained.
- Architecture and code: MatchSocket serialises sends per client. SocketConfiguration validates subscriptions. MatchLedger pages committed history and rebuilds scores. matchStream applies contiguous deliveries. No simulator network calls.
- Security: reviewed origin, cursor bounds, input handling, heartbeat, capacity and disconnect cleanup. No new dependencies. npm audit blocked by registry DNS.
- Regression and performance: [26 tests, both builds and localhost results](TEST_REPORT.md#t07). Fixed roster query contention. Longer saturation and production latency remain untested.
- UI and accessibility: N/A, service only. INR 0. No deployment.
- Documentation and Git: updated API, architecture, decisions, risks, status, matrix, AI log and [walkthrough](WALKTHROUGH.md). Local checkpoint planned as `feat: stream ordered cricket deliveries with native WebSocket recovery`.

## T08 - Complete locally

- Scope and contract: M1 signup, login, logout and admin-only simulation. Changed Flyway V4, Spring security and account services, frontend auth state, launcher key handling, provisioning, test configuration and engineering records.
- Security and quality: reviewed explicit role checks, request validation, credential isolation, bounded rate limits and revocation. Pinned cached JJWT 0.12.6. The first parser configuration failed at startup with an empty algorithm registry. Switched to explicit HS256 key selection and reran verification. Registry DNS blocked fresh advisory checks.
- Architecture and performance: server-controlled roles and expiring session rows. The local limiter shares quotas behind a proxy. See [risks](RISKS.md).
- Verification: [30 tests, two builds, launcher and admin smoke checks](TEST_REPORT.md#t08). No UI change. INR 0 and no deployment.
- Git and documentation: updated API, matrix, setup, security and [walkthrough](WALKTHROUGH.md). Local checkpoint planned as `feat: authenticate accounts and enforce revocable bearer sessions and admin roles`.

## T09 responsive match centre

Implemented the M1–M3 fan interface using existing REST snapshots and ordered WebSocket updates. Added original local artwork, theme preference, compact score, player and innings statistics, interactive charts and catch-up feedback. Kept diagnostics separate. No new dependencies, backend changes, deployment or spend.

Reviewed memory-only authentication, rendered text, stream cleanup, duplicate handling, keyboard navigation and reduced motion. Adjusted narrow scorecard spacing and checked the build and live layout again. See TEST_REPORT for coverage and remaining verification gaps. Four local desktop and mobile captures accompany the Git checkpoint outside the repository.


## T09.1 · Premium visual refinement · 25 December 2026

Implemented T09.1 on top of `b6ecf7f` without altering backend APIs or scoring logic. Bundled self-hosted Fontsource WOFF2 fonts, refined light/dark colour tokens and orange accents, upgraded scoreboard hierarchy, player profile cards, Insights legend/over-strip, and mobile momentum/mini-strip positioning. Verified `npm test` (12/12), `npm run build`, `npm audit --omit=dev` (0 vulnerabilities), and live localhost browser rendering across desktop (`1366x768`) and mobile (`390x844`) in light and dark modes.

## M1–M5 correctness audit

- Task ID: M1–M5 review from 26ab8bd
- Objective: verify the approved local match centre and repair scoring and chat.
- Scope: existing modules only. No M6 work or deployment.
- Affected requirements: M1 through M5.
- Files changed: backend chat, predictions, MatchLedger, MatchSocket and tests, frontend feed, fan panels, history and tests, package test command, launcher, socket probe, environment example and engineering records.
- Requirements audit: M1–M4 passed locally. M5 external approval pending.
- Security review: checked server roles, input handling, header-only provider key, error handling and frontend bundle. Advisory checks blocked.
- Code quality review: removed write-on-read behaviour and unbounded queues. No added dependencies.
- Architecture review: synchronous transactional over settlement and separate post-moderation writes.
- API contract review: original methods and payloads retained. Documented failure responses.
- Automated testing: 31 backend and 13 frontend tests passed.
- Regression testing: isolated PostgreSQL, Flyway, HTTP, restart, sockets and builds passed.
- Performance review: 50 clients, 93 ms maximum on running simulator. Separate integration run peaked at 236 ms.
- UI and accessibility review: styling unchanged. Browser timeout prevented visual and accessibility checks.
- Cost review: INR 0, no external inference or billing.
- Documentation review: updated matrix, decisions, risks, API, test report and walkthrough.
- Git review: local checkpoint with no-reply author. Proposed message “Fix atomic over awards and fail closed on unverified fan chat”.
- Findings and fixes: locked submissions, excluded unplayed overs, restored missed awards, bounded chat fan-out and merged reconnect history.
- Residual risks: provider eligibility and genuine model responses, browser regression and fresh dependency advisories remain unverified.
- Verification evidence: see TEST_REPORT, M1–M5 regression audit.
- Walkthrough preparation: see three fan interaction questions in WALKTHROUGH.
- Final task status: PARTIAL

### M1–M5 verification follow-up

Persistent browser access, health, advancing stream and responsive layout checks now pass. See TEST_REPORT for measurements. No credentials or development records changed. Provider verification, two-browser chat and dependency advisories remain outstanding. Status PARTIAL.
