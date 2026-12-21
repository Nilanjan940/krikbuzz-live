# Krikbuzz Live — Architecture

> **Status:** Initial target architecture. This document describes the intended MVP design, not a claim that these components have already been implemented. Update it as the implementation evolves.

## 1. System overview

The MVP is a modular monolith. A single Spring Boot application exposes the REST API and WebSocket endpoint, runs the demo-match simulator, persists domain data, and coordinates AI tasks. The React client consumes REST endpoints for commands and queries and WebSockets for live events.

```mermaid
flowchart TD
    FAN[Fan / Admin Browser]
    UI[React + Vite Mobile-first UI]
    API[Spring Boot Application]
    AUTH[Auth + Role Checks]
    MATCH[Match + Score Service]
    SIM[Demo Match Simulator]
    WS[WebSocket Hub]
    PRED[Prediction + Leaderboard]
    CHAT[Chat + Moderation]
    AI[AI Commentary + Ask Match]
    DB[(PostgreSQL)]
    LLM[LLM Provider - optional/free quota]

    FAN --> UI
    UI -->|REST + Bearer JWT| API
    UI <-->|WebSocket /ws| WS
    API --> AUTH
    API --> MATCH
    API --> PRED
    API --> CHAT
    API --> AI
    SIM --> MATCH
    MATCH --> DB
    PRED --> DB
    CHAT --> DB
    AI --> DB
    AI -. asynchronous, bounded context .-> LLM
    MATCH --> WS
    CHAT --> WS
```

## 2. Main modules

- **auth/user:** signup, login, password hashing, JWT creation and server-side role enforcement (`FAN`, `ADMIN`). Public signup must never allow a client to choose the `ADMIN` role.
- **match/ball:** match metadata, persisted deliveries, sequence allocation, scorecard calculations and ball-history queries.
- **simulator:** generates one delivery at least every three seconds for match `demo`; it resumes from persisted state after restart and must not create duplicate sequence numbers.
- **websocket:** publishes each committed ball to connected clients. A reconnecting client supplies its last sequence and receives all later events in ascending order before it is switched to live delivery.
- **prediction/leaderboard:** accepts one prediction per fan per innings/over before the over begins, locks it at over start, and awards points when the over is complete.
- **chat:** persists messages, enforces five messages per user per ten seconds, moderates before persistence/broadcast, and returns HTTP 422 for blocked content.
- **ai:** creates one-line commentary asynchronously from the delivery payload; answers Ask the Match questions using verified database-derived facts only. If the provider fails or data is insufficient, use a safe fallback or refuse rather than inventing facts.

## 3. Persistence model (target)

| Table | Important fields | Notes |
|---|---|---|
| `users` | `id`, `name`, `email`, `password_hash`, `role`, `created_at` | Unique email; role assigned by server |
| `matches` | `id`, `name`, `status`, `created_at` | Includes fixed demo match ID `demo` |
| `balls` | `id`, `match_id`, `innings`, `seq`, `over_number`, `ball_number`, `runs`, `extras`, `extra_type`, `is_legal_delivery`, `is_wicket`, `wicket_type`, `batsman`, `bowler`, `created_at` | Unique `(match_id, seq)`; immutable delivery record |
| `predictions` | `id`, `user_id`, `match_id`, `innings`, `over_number`, `bucket`, `points`, `created_at` | Unique `(user_id, match_id, innings, over_number)` |
| `chat_messages` | `id`, `user_id`, `match_id`, `text`, `created_at` | Persist only after moderation passes |

The exact schema may be refined during implementation. Add indexes for match/sequence lookups, match chat chronology, and leaderboard aggregation.

## 4. Cricket scoring rules

- An over is six **legal** deliveries. Wides and no-balls do not increment the legal-ball count; byes and leg-byes normally do.
- Total runs include batter runs and applicable extras. Wickets are counted from wicket events, not inferred from runs.
- Overs are displayed as completed overs plus legal balls in the current over (for example, 7.3).
- Run rate is total runs divided by legal overs bowled; handle zero legal balls without division by zero.
- Sequence numbers are strictly increasing per match and allocated transactionally. A committed ball must exist in storage before it is broadcast.

## 5. WebSocket replay and live hand-off

The client remembers the highest successfully processed `seq` and reconnects with `since=<lastSeq>`. The server must avoid a race between fetching history and subscribing to live events. The intended approach is to serialize per-match publication/replay hand-off:

1. Register the connection in a buffering state for the match.
2. Read persisted balls with `seq > since`, ordered ascending.
3. Send the replay in order.
4. Drain any live events buffered during replay, also in sequence order and without duplicates.
5. Switch the connection to normal live delivery.

Each event uses the required shape, including `type: "ball"` and an integer `seq`. Clients ignore already-processed duplicate sequence numbers and detect gaps so they can reconnect/replay.

## 6. Predictions

- A prediction is scoped to `(match, innings, over)` and has one bucket: `0-5`, `6-10`, or `11+`.
- Submission is accepted only before the target over starts.
- A database uniqueness constraint prevents duplicate predictions even under concurrent requests.
- When the over finishes, calculate its total runs and map it to the same bucket ranges.
- Award 10 points for an exact bucket and 3 points for an adjacent bucket; otherwise award 0.
- Leaderboard totals are derived from persisted prediction points.

## 7. Chat and AI safety

Moderation runs before a message is saved or broadcast. Apply the rate limit server-side (five messages per user in a rolling ten-second window). If moderation blocks a message, return HTTP 422 and do not persist or publish it. If the LLM is unavailable, use a conservative deterministic moderation fallback rather than silently allowing obviously abusive content.

AI commentary is queued after a ball is committed and broadcast; it must never delay the live score event. Commentary input is restricted to the current ball's factual fields. Ask the Match first computes supported facts from the database and supplies only those facts to the model; unsupported questions receive an explicit refusal. Never ask the model to invent missing scores or player statistics.

## 8. Reliability and scale trade-offs

- **MVP choice:** one backend instance and PostgreSQL; Redis pub/sub is deferred because multi-instance scaling is not required for the first demonstrable version.
- **First likely bottleneck at 100,000 fans:** per-instance WebSocket connection capacity, fan-out CPU/network, and database read pressure. A scaled design would add a shared pub/sub layer, multiple stateless WebSocket/API instances, connection-aware load balancing, caching/read replicas, and backpressure/metrics.
- **Restart behaviour:** recover the last committed sequence and scoreboard from PostgreSQL; do not reset the demo match.
- **AI provider failure:** core scoring, ball delivery, predictions and chat should continue where possible; AI-dependent responses should degrade safely.

## 9. Security

- BCrypt password hashing; never store plaintext passwords.
- JWT bearer authentication for protected routes.
- Role checks on the server for admin-only simulation controls.
- Never accept role escalation from public signup payloads.
- Validate request bodies and enforce message length limits.
- Keep provider keys and database credentials in environment variables; commit placeholders only.
