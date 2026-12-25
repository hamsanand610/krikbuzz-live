# Krikbuzz Live engineering instructions

Individual AccioJob India AI Open Round 2 entry, Full Stack Developer — Build. The participant owns the project and must be able to explain every submitted line. Submit by **27 December 2026, 11:59 PM IST**. Plan availability through **31 January 2027**. The total budget is **INR 0**, including fallbacks.

## Start each session

1. Read [project context](docs/PROJECT_CONTEXT.md), [tasks](docs/TASKS.md), the latest [reports](docs/TASK_REPORTS.md), applicable local instructions and the actual Git status. Inspect existing files before editing. Preserve unrelated work.
2. Work on exactly one approved task. State its objective and approach, identify affected [requirements](docs/REQUIREMENTS.md) and check the [contract](docs/API_CONTRACT.md). Ask about genuine conflicts. Never silently change paths, methods, fields or response shapes.
3. Perform authorised routine work, fixes, verification and documentation autonomously. Use secure account integrations. The participant handles credentials, OTPs, CAPTCHAs and account verification. Never request secrets in chat.
4. Respect the scope of each approval. Do not overwrite unrelated work, force-push, fabricate history, backdate, activate billing or use paid resources. Require explicit authority for destructive actions, publication, deployments and submission. T01 publication approval covers only its reviewed initial files.

## Local development and approval

Develop on localhost first. Public deployment requires a demonstration of the complete local application and explicit approval afterward. T03 may research hosting and AI feasibility earlier. Follow the [local workflow](README.md), [reliability requirements](docs/PROJECT_CONTEXT.md) and [mobile design direction](docs/DESIGN_SYSTEM.md). Preserve all official interfaces. Use the configured external PostgreSQL 17 data directory as the sole active cluster.

## Engineering rules

Use a single monorepo and a [modular monolith](ARCHITECTURE.md). Java is mandatory. Use Java 25, stable compatible Spring Boot, Maven Wrapper, PostgreSQL and Flyway. Organise features under `com.krikbuzz.live`. Use React, strict TypeScript, Vite and mobile-first feature folders. Pin justified dependencies and commit lockfiles. Defer visual decisions to T10.

Keep controllers thin, names clear, functions focused and state transitions testable. Isolate persistence, enforce permissions on the server, validate inputs, use established security libraries and keep secrets out of Git, logs and client bundles. Review only authorised assets. Follow [security guidance](docs/SECURITY.md).

Persist before broadcast. Keep sequence numbers across demo cycles, recover missed deliveries in order and keep AI outside the score path. Compute facts from stored data. Never simulate successful AI responses or claim unmeasured performance.

## Finish each task

Apply **every applicable section A–J** of the [quality checklist](docs/QUALITY_CHECKLIST.md). Run success, failure and regression checks, fix in-scope defects and repeat affected checks. Review staged content and author privacy before any commit. Use genuine descriptive messages.

Update the [matrix](docs/REQUIREMENTS_MATRIX.md), task status, decisions, risks, test evidence, AI usage, changelog and walkthrough as affected. Copy the checklist template into the task reports. Distinguish local evidence from live verification. Report exact outcomes, changed files, fixes, residual risks, commit or proposed message and two to five walkthrough questions with answers in simple English. Never claim unrun checks passed. Stop for the next approved prompt.
