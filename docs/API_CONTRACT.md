# Official API contract

The health route is implemented locally. All other endpoints are planned. Keep `:id` as the match path parameter in this specification. The simulator uses `demo`. Use Bearer token authentication for protected operations. Authorise on the server.

## HTTP

| Method | Path | Required request | Specified result |
| --- | --- | --- | --- |
| GET | `/api/health` | No body specified | `{"status":"ok"}` |
| POST | `/api/auth/signup` | `{"email":"...","password":"...","name":"..."}` | `{"token":"...","user":{...}}` |
| POST | `/api/auth/login` | `{"email":"...","password":"..."}` | `{"token":"...","user":{...}}` |
| GET | `/api/matches` | No body specified | Unspecified |
| GET | `/api/matches/:id/balls?since=<seq>` | `since` is the last received sequence | `{"balls":[...]}` in increasing order, every delivery strictly after `since` |
| POST | `/api/matches/:id/predictions` | `innings`, `over`, `bucket` | Unspecified |
| GET | `/api/matches/:id/leaderboard` | No body specified | Unspecified |
| POST | `/api/matches/:id/chat` | `{"text":"..."}` | HTTP 422 for abusive content. Success shape unspecified |
| POST | `/api/matches/:id/ask` | `{"question":"..."}` | `{"answer":"..."}` |
| POST | `/api/matches/:id/simulate` | Admin only. Body unspecified | Unspecified |

Ellipses denote variable content in the supplied shapes. They are documentation notation. Official buckets are `0-5`, `6-10` and `11+`. See [M4 and M5](REQUIREMENTS.md) for locking, scoring and moderation.

## Native WebSocket

Connect to `/ws?matchId=<id>&since=<seq>`. Each delivery contains the fields shown in `{"type":"ball","seq":1}` plus relevant delivery and score data. The number 1 is illustrative. Replay every missed delivery after the cursor before live ones. Preserve order and sequence continuity across cycles. A native client must work without Socket.IO, STOMP or SockJS.

## Open design work

The exact user fields, score payloads, unspecified response bodies, error formats beyond stated rules and additional event types remain undecided. Document extensions separately at T05 and add only necessary, compatible endpoints. Never replace a required name or shape.
