# Verification log

## T04 · Local foundation · 24 December 2026

| Check | Result | Evidence |
| --- | --- | --- |
| Client install | PASS on Windows x64 | Missing registry metadata prevented ordinary offline resolution. Seeded the lock from cached npm tarball manifests and verified SHA-512 integrity. Normalised with npm install --package-lock-only and installed 22 packages with npm ci --offline --ignore-scripts. Only Windows x64 native bindings were available. |
| Client contract | PASS | npm test passed 6/6 checks covering success, HTTP failure, wrong status, extra fields, unexpected media type and network failure. |
| Client production build | PASS | npm run build completed strict TypeScript checking and the Vite production bundle. |
| Full Maven verify | BLOCKED | Maven Central was unreachable for the wrapper download. Cached Maven 3.9.16 in offline mode lacked the WebSocket, Validation and Flyway starters, Flyway PostgreSQL module and managed JDBC driver. |
| Spring MVC contract | PASS in isolation | Compiled the actual main and test sources with Java 21 using a temporary Maven manifest containing the cached Web MVC and Security starters and their test starters. Surefire lacked launcher 6.0.3. Used the installed JUnit 6.0.1 launcher and engine with the Mockito agent. All three tests passed with the application properties on the classpath. |
| Local HTTP | PASS in isolation | Started the compiled web subset and Vite together on loopback. The proxy returned 200 for the page, 200 with exactly `{"status":"ok"}` for GET /api/health and 403 for GET /api/matches. Stopped both test processes. |
| PowerShell | PARTIAL | With the offline npm cache, the script installed packages, tested and built the client, then reported the wrapper download failure with a nonzero exit. |
| Browser and accessibility | BLOCKED | The browser timed out reaching the isolated local server. Reviewed status semantics, keyboard control, focus style and responsive CSS in source only. |
| Database integration, advisories and deployment | NOT RUN | Native PostgreSQL 17 was previously JDBC-tested. This application still needs a complete Maven build, startup with native credentials and current dependency advisory checks. No hosting or load test performed. |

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
