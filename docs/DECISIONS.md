# Engineering decisions

| ID | Decision | Reason | Consequence |
| --- | --- | --- | --- |
| D01 | One repository and a modular Java monolith | One participant can review a contract and its callers in one change | Enforce feature boundaries to prevent tight coupling |
| D02 | PostgreSQL is authoritative | Reconnects and restarts require durable ordered history | Persist before publishing and plan a recovery mechanism |
| D03 | Use native WebSocket and a permanent match cursor | Preserve the official client protocol across simulation cycles | Separate cycle identity from delivery sequence |
| D04 | Keep commentary asynchronous behind an AI interface | Provider latency and quotas are unpredictable | Bound retries and surface unavailable results |
| D05 | Start with documentation and local configuration examples | Keep T01 reviewable and avoid premature dependencies | Initialise application folders only in T04 |

D01–D04 record approved design direction. Implementation and provider choices remain pending. Record any change with its task, evidence and trade-off.
