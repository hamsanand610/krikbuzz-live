# Walkthrough preparation

## T04.2 · Local services

**How was persistence demonstrated?** A test row was committed before shutdown and read after the server start time changed. The test removed only its own table.

**Why does stop leave other services alone?** The launcher checks the project, PID, process name and creation time. PostgreSQL also needs the matching cluster and postmaster. The application and frontend each receive a unique local shutdown signal.

## T04.1 · Integration

**How was the database connection confirmed?** A query found the running application's tagged JDBC session and the Flyway history table. The public health response stays independent of that query.

**What did the frontend check cover?** The built page loaded over HTTP and Vite forwarded the health request successfully. Browser rendering still needs a separate check.

The 20-minute walkthrough accounts for 50% of the final evaluation. Demonstrate only what exists. Keep the current architecture clearly labelled as proposed.

## T01 · Five questions

**1. What is a monorepo?** One Git repository holds related projects. Here the client, server, tests and documentation can change together. A reviewer can see both sides of a contract change in one commit.

**2. Why a modular monolith?** One Java deployment is easier for an individual to run on a limited budget. Separate feature packages still give scoring, authentication and chat their own responsibilities. They share process resources, so slow work needs isolation.

**3. Why use .gitignore?** It keeps untracked local files such as credentials, build results and logs out of normal staging. It cannot protect a secret already tracked or deliberately added. Always review the staged diff.

**4. Why commit an environment example?** It shows which settings the application is expected to need while leaving private values blank. Each environment can supply its own values without publishing them.

**5. Why track requirements?** The matrix connects each acceptance condition to a module, task and evidence. For example, a documented replay design does not demonstrate that 50 clients received every delivery. Tests and live verification are separate.

## T04 · Foundation

**What does a green health check prove?** The API returned the required JSON. It does not prove that database queries, scoring or other features work.

**Why does the client use a relative path?** The browser sends the request to the same origin. Vite forwards it to the local backend, so development needs no broad cross-origin permissions.

**Why can health tests run without PostgreSQL?** The MVC test loads the controller and security filters. Full startup also needs the database configuration and migration dependencies.

## Java runtime target

**Why does the project now target Java 25?** The approved upgrade changes the runtime target to Java 25 LTS. The Java 21 checks in the T04 record are historical. The backend now compiles and all three current tests pass on Java 25.

**Why is PostgreSQL JDBC versioned explicitly?** The dependency scan found two high-severity issues in the Spring-managed 42.7.10 release. Version 42.7.12 contains the fixes, and the follow-up scan found no known CVEs.

## Later demonstrations

Prepare a reconnect during an over, a grounded answer and an unsupported question. Explain transaction boundaries, sequence ordering, AI failures, the data model, scale risks at 100,000 fans and what the tests and deployment can actually prove. These demonstrations are pending.

## T05

**What happens if a writer retries?** The match lock serialises writers. The same event ID and outcome return the original sequence. A new event needs the latest cursor.

**Why does 2.5 mean 17 balls?** It represents two overs of six and five more legal balls. Rates use the integer count, so a wide adds runs without using a ball.

## T06

**Why can two timers produce only one ball?** Each needs the same due match row. One locks it and moves its deadline. A concurrent timer skips the lock or sees the new deadline.

**What if the server stops after commit but before notification?** The cursor and ball are already durable. Replay recovers the missed sequence. The next timer resumes from the stored deadline.

## T07

**What if a new ball arrives during replay?** The sender keeps reading after its cursor until it catches up. Every ball uses the same ordered path.

**Can a slow phone stall the match?** Each connection has its own writer. The simulator only signals new work. A disconnected phone can resume from its last applied sequence.

## T08

**Why store a session when using JWT?** A valid signature alone cannot tell us that the user logged out. The session row lets us revoke access immediately.

**Can someone sign up as admin?** Signup rejects extra fields and the database defaults to FAN. A local operator must verify and promote a specific account UUID.

## T09

**How does a new score reach the screen?** Start from the snapshot cursor. The socket sends the next delivery and official innings frames. The UI projects player changes, then checks the server snapshot after each over.

**Why do two deliveries share an over label?** Wides and no-balls do not consume legal balls. Sequence numbers identify individual events.

## M1–M5 audit

**Why can a completed innings leave a pick unscored?** An unplayed over has no deliveries. A played over with zero runs has at least one delivery. Only the latter is scored.

**Why does an unavailable classifier stop posting?** A local filter can reject obvious abuse but cannot prove AI approval. A 503 leaves the message out of storage and the stream.

**How do live balls stay responsive?** Each fan has a separate writer and a bounded chat queue. The writer checks persisted balls before sending more chat.
