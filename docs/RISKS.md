# Open risks

| Risk | Impact | Next evidence or mitigation |
| --- | --- | --- |
| Local verification boundary | The browser cannot reach the isolated session | Open the URL printed by dev-start in the host terminal and check rendering and console errors |
| Recovery copy age | The initial cold backup predates subsequent development | Before future migrations take and verify a new backup. Never run the original cluster alongside the restored one |
| Platform-specific cache | Optional native frontend packages differ by platform | Verify the Windows lock on the intended build platform before deployment |
| Deadline on 27 December 2026 at 11:59 PM IST | Very little time for T02–T26 | Prioritise mandatory functionality and disclose incomplete work |
| Five-day commit wording | Eligibility cannot be inferred | Seek organiser clarification. Preserve genuine timestamps |
| Continuous Java hosting | Sleep or limits may stop the demo | T03 check free eligibility, background execution, WebSocket support, memory and connections |
| Persistent storage | At least 28,800 deliveries per day, 864,000 per 30 days before indexes and related data | T03 check storage limits. T05 estimate actual row and index costs without losing replay |
| AI quotas | One line per delivery plus moderation and Q&A may exhaust capacity | T03 compare request and token limits, eligibility and failure behaviour. ChatGPT access does not imply API credits |
| Fan-out | 50 continuously connected clients imply at least 1,440,000 ball messages per day | T21 measure latency, bandwidth, queues and slow consumers |
| Replay overlap | New deliveries can arrive during recovery | T08 and T21 test interleaved writes, duplicate suppression, restart and reset |
| Free availability through 31 January 2027 | Trial expiry, bandwidth or quota changes can interrupt evaluation | T03 verify terms and T23 recheck deployment and recovery before links lock |

All quantities are arithmetic projections at one delivery per three seconds. They are not measurements. No hosting or AI provider has been verified. Keep spend at INR 0.

## T05 replay capacity

HTTP replay currently materialises all missed rows. Before prolonged looping, measure reconnect memory and stream large histories without truncating the response. Preserve the rules and roster order used by stored cycles when evolving scoring.

## T06 timing

The database clock prevents duplicate slots. Long pauses or outages can delay delivery. Monitor actual intervals and history growth before public use. Future event listeners must enqueue work promptly to protect the scheduler.

## T07 fan-out

Each active socket reads independently. Roster loading shares one database connection per reader. Recheck database load and proxy upgrade settings before increasing the 64-session limit. Local samples do not establish internet latency or long-term throughput.

## T08 account limits

The in-process login limit resets on restart and clients behind Vite share an address. Revisit proxy trust and shared throttling before deployment. Monitor BCrypt CPU and database pool contention. Email syntax validation does not verify mailbox ownership.

## T09 client limits

A very long cycle with many illegal balls can exceed 384 deliveries. Incomplete history hides aggregate charts. Tab memory holds the authenticated session and score cursor. Reloading fetches a fresh snapshot and requires sign-in again.

## Fan interactions

AI approval requires a supported, eligible free model and private server configuration. Without it chat posting fails closed. The limiter is local to one backend process. History recovery covers the latest 50 messages. Reassess multi-instance limits before scaling. Legacy award reconciliation reads affected cycles on startup and may need batching at larger volumes.
