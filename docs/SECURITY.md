# Defensive security guidance

Review only this project and authorised infrastructure. Avoid offensive testing of third-party services. Record findings, fixes and remaining uncertainty in [task reports](TASK_REPORTS.md).

## Current repository controls

Use the tracked [.env.example](../.env.example) only as a naming guide. Supply values at runtime through an ignored local environment or a secure deployment store. Browser-visible values are public. Keep provider keys, signing secrets and database passwords server-side. Git ignore patterns cannot remove tracked secrets. Inspect staged paths, diffs and author metadata before publishing.

If a credential is exposed, stop publication, privately notify the owner, revoke or rotate the credential and review affected logs and history. Coordinate any history changes with the owner. Never paste a secret into an issue, test report or chat.

## Development foundation

Anonymous GET access is limited to health, match snapshots and ordered delivery replay and the read-only /ws upgrade. Spring enforces same-origin browser upgrades. Native clients may omit Origin. The hub caps senders at 64, closes excess peers with 1013, rejects incoming application data and uses a three-second Tomcat blocking send timeout. Pings run about every 15 seconds with a 45-second pong deadline. Only the internal ledger accepts scoring commands. The stateless filter chain retains CSRF protection and denies other requests. No default password login or public monitoring endpoints are configured. Keep the server on loopback during development. Browser checks omit credentials and reject redirects. The client displays generic failures. Keep the private database launcher, credentials and downloaded wrapper JAR outside version control.

The local runtime keeps PostgreSQL files, backup, logs and ownership records outside Git. Restrict the directory to the current Windows account and SYSTEM. Select only trusted installation paths. The launcher decrypts the application login for the database client and backend only. It validates the database identity and uses private stop files for Vite and the local Spring profile. Never use a PID or port alone to terminate a service.

## Planned application checks

- Hash passwords using BCrypt. Validate tokens through maintained libraries. Derive roles on the server and deny unauthorised administration.
- Validate request bodies, cursors, message sizes and origin policy. Scope access by match and user. Use parameterised database access and least-privilege accounts.
- Avoid sensitive logs, verbose errors and production debug settings. Separate local, test and production configuration. Restrict monitoring endpoints.
- Moderate before broadcasting, render text safely and treat model output as untrusted. Bound queues, retries and request time.
- Review lockfiles and dependency advisories with recognised defensive tools when manifests exist. Verify fixes and record accepted residual risks.

These controls require implementation evidence before they can be considered effective.
