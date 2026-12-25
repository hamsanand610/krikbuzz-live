# Quality checks for every approved task

Use this checklist from T01 onward. Review the actual changes, fix in-scope defects and repeat affected checks. Never disable a failing test to obtain a pass. Report genuine blockers and independently completed work. Finish all applicable checks before closing the task.

| Result | Meaning |
| --- | --- |
| PASS | Executed and verified successfully |
| FAIL | Verification failed |
| BLOCKED | A specific dependency prevents progress |
| N/A | Inapplicable, with reason |
| NOT RUN | Not executed, with reason |

Build defensively throughout each feature. Use targeted checks during implementation. At feature completion consolidate A–J into one review covering requirements, behaviour, authentication, permissions, input validation, dependency advisories, errors, regressions, performance, reliability, maintainability, documentation and applicable accessibility checks. Correct problems, repeat affected checks and report outcomes concisely.

## A. Official requirements

Read the [catalogue](REQUIREMENTS.md) and [API contract](API_CONTRACT.md). Identify affected IDs and conflicts. Verify existing behaviour and preserve exact methods, paths, required fields and response shapes. Update the [matrix](REQUIREMENTS_MATRIX.md) without silently changing the brief.

## B. Defensive security

Review staged secrets, configuration separation, server-side access, input validation, logs, errors, established libraries, database safety, cross-origin rules, least privilege and production debug settings. Use recognised defensive advisory checks for dependencies. Limit reviews to authorised assets. Record corrections and residual risks. Never claim complete absence of vulnerabilities. Follow [security guidance](SECURITY.md).

## C. Clean code

Check names, formatting, small focused functions, feature boundaries and separation of responsibilities. Remove unnecessary abstractions, dependencies, duplicates, dead code, unused imports, misleading comments, unexplained constants and debug output. Reject false placeholders and unrelated changes.

## D. Architecture

Maintain the modular monolith and feature-based Java and frontend organisation. Separate presentation, business rules and database access. Prevent circular dependencies, preserve testability and record significant [decisions](DECISIONS.md).

## E. Functional and regression checks

Run relevant automation, success cases, invalid inputs, expected failures and existing regression suites. Exercise concurrency, restart and recovery when affected. Correct failures and rerun. Record commands, outcomes and untested limits in the [test report](TEST_REPORT.md).

## F. Performance and reliability

Review database calls, network requests, resource use, blocking, recovery, timeouts and leaks. Keep AI calls outside live score delivery. Protect the under-one-second target and distinguish measurements from estimates.

## G. Frontend

Inspect rendered mobile, tablet and desktop views. Check keyboard access, screen-reader labels, contrast, reduced motion, loading, empty, failure, offline and reconnect states. Check overflow, console errors and alignment with the approved design.

## H. Cost and infrastructure

Keep INR 0 total spend. Check current free eligibility and limits, storage, bandwidth, API quotas and service lifetime where relevant. Document limitations. Never enable billing or paid fallback paths.

## I. Documentation and Git

Update affected documents, tasks, matrix, decisions, AI log and verification evidence. Review every staged path, diff and author address. Exclude secrets and local machine details. Run `git diff --cached --check`. Use honest, meaningful commits with real timestamps. Verify remote state after approved publication.

## J. Walkthrough

Explain implementation, technology choices, internal flow, file responsibilities, failures and trade-offs. Add two to five concise questions and answers in simple English to the [walkthrough](WALKTHROUGH.md).

## Reusable completion record

Copy into [task reports](TASK_REPORTS.md) for each task. Fill every field with the outcome and evidence or reason. Adapt task-specific checks as the project evolves.

```text
Task ID:
Objective:
Scope:
Affected requirements:
Files changed:
Requirements audit:
Security review:
Code quality review:
Architecture review:
API contract review:
Automated testing:
Regression testing:
Performance review:
UI and accessibility review:
Cost review:
Documentation review:
Git review:
Findings and fixes:
Residual risks:
Verification evidence:
Walkthrough preparation:
Final task status: COMPLETE / PARTIAL / BLOCKED
```
