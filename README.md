# Krikbuzz Live

A mobile-first cricket match centre for the **AccioJob India AI Open · Round 2 · Full Stack Developer — Build** individual challenge.

**T01 · Engineering foundation.** This repository contains project documentation, configuration examples and review standards. There is no runnable application, deployment or measured performance result yet.

## The match experience we plan to build

A fan follows the live score, loses connectivity for an over and reconnects. The feed should fill in each missed delivery in order and resume live updates. The fan can ask who scored the most runs and get an answer checked against the scorebook.

- Keep the `demo` match running across repeated innings and match cycles, with a delivery at least every three seconds.
- Target delivery to connected fans in under one second. Preserve the score path when the AI provider is slow.
- Support sign-up, role-based controls, free points-only predictions, rankings and moderated match chat.
- Generate commentary from actual deliveries. Answer questions using verified match data.
- Design for phones, keyboard users, assistive technology and unreliable connections.

## Planned implementation

A React and strict TypeScript client built with Vite will use REST for requests and a native WebSocket for live updates. A Java 21 Spring Boot application will own scoring, access control and persistence. PostgreSQL will hold the delivery history. A separate worker inside the application will handle AI calls.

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
