# Verification log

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
