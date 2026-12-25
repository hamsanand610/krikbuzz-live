# Official API contract

Health, match list, replay, signup, login, logout and admin simulation are implemented locally. Keep `:id` as the match path parameter in this specification. The simulator uses `demo`. Use Bearer token authentication for protected operations. Authorise on the server.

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

## Local authentication

Signup and login accept JSON and return HTTP 200 with token and user (id, name, email and role). Public signup always creates FAN. Send `Authorization: Bearer <token>` for protected routes. POST `/api/auth/logout` revokes this session and returns 204. POST `/api/matches/demo/simulate` requires ADMIN and no body. It returns a due delivery or 204 when the clock is not due.

Auth errors use an error code in `{"error":"..."}`. Invalid inputs return 400, bad credentials or invalid tokens 401, denied access 403, duplicate signup 409 and throttled requests 429.

## Local scoring payloads

GET `/api/matches` returns an array. Each snapshot contains id, cycle, overs, lastSeq, teams with ordered players, started innings, result, batting, bowling and lastSix (current cycle). Innings expose runs, wickets, legalBalls, overs as text, target, remainingRuns, remainingBalls, currentRate, requiredRate, striker, nonStriker, bowler, freeHit and complete. Undefined rates are null. Result states are FIRST_INNINGS, CHASE, WON and TIE.

Start replay at zero or resume from lastSeq. Missing, malformed or negative cursors return 400. Unknown matches return 404. Each ball contains seq, cycle, innings, striker, nonStriker, bowler, outcome (bat, extra, additional, dismissal), runs and legal. Sum runs per innings and count legal balls to derive progression, over groups and scores at dismissals. The striker is the dismissed player for supported wickets. A caught-up cursor gives `{"balls":[]}`.

## Native WebSocket

Connect to `/ws?matchId=<id>&since=<seq>`. Each delivery contains the fields shown in `{"type":"ball","seq":1}` plus relevant delivery and score data. The number 1 is illustrative. Replay every missed delivery after the cursor before live ones. Preserve order and sequence continuity across cycles. A native client must work without Socket.IO, STOMP or SockJS.

T07 accepts one matchId (1-64 ASCII letters, digits, underscores or hyphens) and a nonnegative decimal since through the latest committed sequence. The server rejects unknown matches and invalid cursors during upgrade. No client application messages are accepted.

Each ball carries type, seq, matchId, recordedAt (database insertion time in epoch milliseconds), ball (REST replay structure), innings and result after that delivery. A separate `{"type":"ready","seq":42}` control frame marks the end of the handshake snapshot, even when no replay was needed. The next delivery follows that sequence. Native ping and pong frames are handled by the transport.

## Open design work

The exact user fields, score payloads, unspecified response bodies, error formats beyond stated rules and additional event types remain undecided. Document extensions separately and add only necessary, compatible endpoints. Never replace a required name or shape.

## Local M4 and M5 extensions

Overs are one-based. The first delivery, including a wide or no-ball, closes that over. Duplicate or late submissions return 409. GET /api/matches/:id/predictions/mine requires a session. Null points mean pending or unplayed. Only scored entries count toward the current cycle leaderboard, ordered by points, exact hits, fewer scored picks, name and account ID.

Public GET /api/matches/:id/chat returns the latest 50 messages in chronological order. A valid session is required to POST. Success returns 201 and a chat frame after commit. A rejected message returns 422, the sixth attempt within ten seconds returns 429, and missing or inconclusive moderation returns 503. Reconnect clients merge history by ID after ready.
