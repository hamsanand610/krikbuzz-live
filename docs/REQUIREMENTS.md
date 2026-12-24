# Competition requirements

Source: participant-supplied T00 competition brief and T01 clarifications. This catalogue records the supplied terms. See the [API contract](API_CONTRACT.md) for mandatory interface details and the [matrix](REQUIREMENTS_MATRIX.md) for evidence status.

## Mandatory scope

Build from scratch as an individual. Use Java for the backend. Provide a mobile-first live scoreboard and ball-by-ball feed. Use a persistent store for users, deliveries, predictions and chat. Keep the simulated match ID exactly `demo` and loop without manual intervention. Use an actual LLM for commentary, Q&A and moderation. Preserve the HTTP and native WebSocket interfaces.

- **M1 — Authentication and roles.** Signup and login return token and user. Hash passwords securely, verify Bearer tokens and enforce fan and admin roles server-side. Reject client role escalation.
- **M2 — Live scoring.** Persist every delivery with increasing sequence. Count runs, wickets, legal balls, overs, run rate and supported extras correctly. Restore on restart. Loop demo continuously with at least one delivery every three seconds.
- **M3 — Live delivery and replay.** Use native WebSocket. Every connected fan receives every ball in under one second, including the 50-client test. Replay all missed balls after since before live events, in order without gaps or duplicates during concurrent writes or cycle resets.
- **M4 — Free points-only interaction.** Accept one submission per fan per over before it starts. Lock at over start. Award 10 points for the correct bucket and 3 for an adjacent bucket. Show live rankings. No money, wagers, deposits, cash redemption, betting advice or monetary rewards.
- **M5 — Moderated fan chat.** Persist match chat and broadcast approved messages in real time. Limit each fan to five messages per ten seconds. Use AI moderation, reject abusive content with HTTP 422 and never broadcast unapproved text.
- **M6a — AI commentary.** Generate one LLM commentary line per delivery from actual data without invented events, names or statistics. Keep distribution independent and handle quotas and errors transparently.
- **M6b — Grounded match Q&A.** Use an LLM with stored match data. Support top scorer, compute numerical facts in trusted logic, validate answers and refuse unsupported questions. Never invent statistics.
- **M7 — Product quality.** Deliver a responsive mobile-first UI with accessible contrast, keyboard and screen-reader access, reduced motion, loading, empty, error, connection loss and recovery states. No broken or misleading controls.

## Good-to-have features

- **G1 — Two instances.** Use Redis Pub/Sub to communicate across two instances.
- **G2 — Innings summary.** Generate an AI summary with three verified highlights at the end of each innings.

## Bonus features

- **B1 — Wicket notifications.** Deliver push notifications for wickets.
- **B2 — Offline scorecard.** Provide an offline-capable scorecard PWA.
- **B3 — Voice Ask the Match.** Support voice input for Ask the Match.

## Evaluation supplied by the participant

| Area | Marks |
| --- | ---: |
| Authentication and roles | 10 |
| Live feed and data model | 12 |
| Real-time communication | 20 |
| Predictions and leaderboard | 15 |
| Fan chat | 10 |
| AI features | 18 |
| Engineering | 15 |
| **Total** | **100** |
| Published bonus allocation | +30 |

The project accounts for 50% of the final evaluation. The 20-minute AI code walkthrough accounts for the other 50%. No separate mark allocation was supplied for M7, G1 or G2.

## Project decisions and internal targets

The INR 0 budget, modular monolith, proposed stack, design concept and Top 20 aspiration guide implementation. Prioritise mandatory work, then B2, B1 and B3 in that order for bonus work. Gate G1 on reliable single-instance behaviour and free infrastructure. See [project context](PROJECT_CONTEXT.md) for delivery constraints.

## Unresolved wording

The five-day commit wording needs clarification from the organiser. Do not infer eligibility or backdate work. Bonus stacking, exact latency measurement boundaries, supported extras, over indexing, ranking tie rules and unspecified API shapes remain open. Record decisions separately from official requirements.
