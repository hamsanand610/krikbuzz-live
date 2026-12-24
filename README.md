# Krikbuzz Live

A mobile-first cricket match centre for the **AccioJob India AI Open · Round 2 · Full Stack Developer — Build** individual challenge.

**Development foundation.** The React status page calls the public Spring MVC endpoint `GET /api/health`. It expects HTTP 200 and exactly `{"status":"ok"}`. This checks the web process. It does not query PostgreSQL or report match readiness. All other routes are closed. See the [verification log](docs/TEST_REPORT.md) for integration and deployment limitations. No deployment exists.

## Build and test

Use JDK 25 for the backend, and Windows x64, Node 22.22.1 and npm 10.9.4 for the frontend configuration. From the repository root in PowerShell, run `.\scripts\setup.ps1 -JdkHome $env:JAVA_HOME`. Supply the installed JDK 25 folder instead if `JAVA_HOME` is unset. The script temporarily selects that JDK, installs locked packages from npm with lifecycle scripts disabled, runs the client tests and production build, and invokes Maven verification. The two builds report failures independently. No database credentials are required for contract tests.

- In `frontend/`, run `npm ci --ignore-scripts`, `npm test` and `npm run build`. The output is `dist/`. Vite 8.3.8 is pinned in the manifest and lockfile. Windows x64 is the verified build platform.
- In `backend/`, run `.\mvnw.cmd -B verify` on Windows or `./mvnw -B verify` on Unix. The launchers fetch Apache Maven Wrapper 3.3.4 over HTTPS with curl. The wrapper selects Maven 3.9.16. First use requires Maven Central. The output is `target/live-0.1.0-SNAPSHOT.jar`.

## Run locally

1. Start the dedicated native PostgreSQL 17 database. In the backend process, set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` through the private launcher or a secret store. See [.env.example](.env.example) for names and example connection values. Spring does not automatically load that file. Use a dedicated non-superuser and an empty development database. Flyway may create its history table. Domain migrations belong to T05.
2. From `backend/` run `.\mvnw.cmd spring-boot:run`. The default listener is `127.0.0.1:8080`. In another terminal run `npm run dev` from `frontend/`. Open [the local page](http://127.0.0.1:5173) and use **Check again** to retry.
3. Vite proxies `/api` to the backend in development. Serve the production bundle behind a same-origin API proxy. Only the public path `VITE_API_BASE_URL` belongs in the frontend environment. The default is `/api`. Keep all credentials out of client files.

## Verify the integrated build

From the repository root, inside the private PostgreSQL launcher's command block, run `.\scripts\verify-integration.ps1 -JdkHome $env:JAVA_HOME` in PowerShell 7.4 or later. Supply the JDK 25 folder explicitly if needed. This requires the built JAR, frontend bundle, installed Vite, psql and the launcher's scoped environment. The check verifies the dedicated database and role, starts the JAR and Vite preview on loopback, and checks the JDBC session, Flyway history and both HTTP responses. It stops its own app processes. Add `-PreviewSeconds 60` to inspect [the page](http://127.0.0.1:5173) during the check.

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
