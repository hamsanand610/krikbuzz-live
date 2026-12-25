# Project context

Krikbuzz Live is an individual AccioJob India AI Open Round 2 Full Stack Developer — Build entry. Round 1 is complete. The participant is responsible for the work and must explain each submitted line. The goal is a Top 20-quality entry. The score is split equally between project and walkthrough.

## Delivery constraints

- Public GitHub monorepo `krikbuzz-live` on `main`. Build from scratch, use genuine commits and leave the license unselected.
- Deadline **27 December 2026, 11:59 PM IST**. Links lock after submission. Maintain availability through **31 January 2027**.
- Total spend **INR 0**. Verify eligibility and operational limits before choosing providers. No paid fallbacks, billing or quota circumvention.
- Work on one approved task at a time. Read [engineering instructions](../AGENTS.md), [task status](TASKS.md) and [latest reports](TASK_REPORTS.md). The planning conversation supplies approvals.

## Localhost first

Demonstrate the complete application locally and obtain explicit approval before any public deployment. Hosting and AI feasibility research may precede the demo. Keep T03 open until supported by evidence.

Prioritise backend correctness and recovery. Persist accurate scores and increasing delivery sequences through restarts and demo loops. Target at least one delivery every three seconds and delivery to 50 connected clients in under one second. Replay missed events in order, handle overlapping live traffic without duplication and recover after reconnects. Enforce identity, permissions and moderation on the server. Keep commentary asynchronous, ground Q&A in persisted facts and preserve the [full requirements](REQUIREMENTS.md) and [contract](API_CONTRACT.md). Retain optional Redis, innings summaries, offline PWA, voice questions and wicket notifications in scope. These remain targets.

## Technology direction

- Browser: React, strict TypeScript, Vite, Tailwind CSS, Radix UI, Motion, TanStack Query, React Hook Form, Zod, Recharts, Lucide React and native WebSocket. Add Zustand only if justified. Vite PWA is planned for offline support.
- Server: Java 25 LTS, compatible stable Spring Boot, Maven Wrapper, Spring MVC, Security, native WebSocket, JPA, Hibernate, Validation, Scheduling, Actuator, Jackson, PostgreSQL, HikariCP, Flyway, BCrypt and an established JWT library.
- AI: Spring RestClient behind a provider interface with structured outputs, timeouts and bounded retries. Evaluate eligible free Groq or Gemini access and optional local Ollama. No provider selected.
- Delivery: GitHub Actions, Docker-compatible hosting, Docker Compose where available and optional Redis. Introduce dependencies per task with pinned versions and lockfiles.

## Repository evolution

T04 adds `frontend/` and `backend/` and the local health endpoint. T03 feasibility remains open. Introduce `tests/contract/`, `tests/e2e/`, `tests/performance/`, `infra/`, workflows and deployment files as their approved tasks require. Follow the [architecture](../ARCHITECTURE.md) and [contract](API_CONTRACT.md).
