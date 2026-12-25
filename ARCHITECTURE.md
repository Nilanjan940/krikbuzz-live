# Krikbuzz Live — Architecture

## 1. System Overview

Krikbuzz Live follows a modular-monolith architecture.

A single Spring Boot application exposes REST APIs and a WebSocket endpoint. It handles authentication, match operations, simulator execution, scorecard calculations, predictions, leaderboard processing, fan chat and Ask Match.

PostgreSQL provides persistent storage. The React frontend consumes REST APIs for queries and commands and WebSockets for live match events.

The deployed demo match is driven by a continuously running simulator that generates synthetic cricket deliveries.

```mermaid
flowchart TD
    FAN[Fan / Admin Browser]
    UI[React + TypeScript Frontend]
    API[Spring Boot Application]

    AUTH[Authentication and Authorization]
    MATCH[Match and Scorecard Services]
    SIM[Demo Match Simulator]
    WS[WebSocket Handler]
    PRED[Predictions and Leaderboard]
    CHAT[Fan Chat and Moderation]
    ASK[Database-grounded Ask Match]

    DB[(Neon PostgreSQL)]

    FAN --> UI
    UI -->|REST / HTTPS| API
    UI <-->|WebSocket / WSS| WS

    API --> AUTH
    API --> MATCH
    API --> PRED
    API --> CHAT
    API --> ASK

    SIM --> MATCH

    MATCH --> DB
    PRED --> DB
    CHAT --> DB
    ASK --> DB

    MATCH --> WS
    CHAT --> WS
```

## 2. Technology Stack

| Component | Implementation |
|---|---|
| Backend language | Java 21 |
| Backend framework | Spring Boot |
| REST APIs | Spring Web |
| Authentication | Spring Security and JWT |
| Password hashing | BCrypt |
| Persistence | PostgreSQL |
| Data access | Spring JDBC / JPA |
| Database migrations | Flyway |
| Real-time delivery | Spring WebSocket |
| Frontend | React and TypeScript |
| Frontend tooling | Vite |
| Styling | Tailwind CSS |
| Testing | JUnit 5, Spring Boot Test, H2 |
| Backend hosting | Render |
| Database hosting | Neon |
| Frontend hosting | Netlify |

## 3. Backend Modules

### Authentication and User Management

Responsibilities:

- Fan registration and login.
- Password hashing using BCrypt.
- JWT generation and validation.
- Authentication of protected requests.
- Server-side authorization based on roles.

Public signup must not allow users to choose or escalate their own role.

The application distinguishes fan and administrator permissions. Simulation controls are restricted to administrators.

### Match and Ball Management

Responsibilities:

- Match metadata and lifecycle operations.
- Persisted delivery records.
- Ball sequence tracking.
- Scorecard calculations.
- Batter and bowler statistics.
- Over history.
- Match history and filtering.

A delivery is persisted before it is broadcast to connected clients.

### Demo Match Simulator

The simulator generates deliveries for the `demo` match at approximately three-second intervals.

It maintains persisted match state and advances the sequence as deliveries are generated.

The simulator supports the live demonstration without depending on an external cricket data provider.

**Important:** Simulator-generated scores and events are synthetic and should not be presented as actual live cricket results.

### WebSocket Handler

The WebSocket handler supports:

- Match-specific connections.
- Reconnection using the last received sequence.
- Historical delivery replay.
- Live ball broadcasting.
- Chat and commentary event broadcasting.

The client connects using:

```text
/ws?matchId={id}&since={lastSeq}
```

The server retrieves deliveries after the supplied sequence in ascending order and sends them to the reconnecting client.

A synchronized per-match hand-off coordinates replay and live delivery registration to reduce the risk of missing events during reconnection.

The frontend tracks processed sequences and avoids applying duplicate ball events.

### Predictions and Leaderboard

Responsibilities:

- Prediction submission.
- Prediction validation and locking.
- Over-run bucket calculation.
- Points allocation.
- Prediction history.
- Leaderboard aggregation.

The supported prediction buckets are:

- `0–5`
- `6–10`
- `11+`

The application evaluates predictions against the completed over and updates the associated points.

### Fan Chat and Moderation

The chat module supports persistent messages and real-time broadcasting.

The server:

1. Checks authentication and fan authorization.
2. Validates message content and length.
3. Applies rate limiting.
4. Runs keyword-based moderation.
5. Persists accepted messages.
6. Broadcasts accepted messages to connected clients.

Current rate limit:

**Five messages per user per ten-second window.**

The maximum message length is 500 characters.

The current moderation service uses a predefined blocked-word list and word-boundary matching. It is not a semantic or AI-based moderation model.

The rate limiter uses in-memory state, so its counters reset after a backend restart and are not shared across multiple backend instances.

### Ask Match

Ask Match answers a defined set of questions using database-derived match facts.

Supported categories include:

- Current innings score.
- Wickets.
- Overs and legal deliveries.
- Current run rate.
- Current batting pair.
- Latest-over runs.

Question classification selects the corresponding deterministic database-backed operation.

Unsupported questions receive a safe fallback response. Explicit requests to fabricate match information are rejected.

The current implementation deliberately avoids asking a language model to invent factual match statistics.

## 4. Persistence and Data Flow

PostgreSQL is the source of truth for persistent match and application data.

Important logical data entities include:

| Entity | Purpose |
|---|---|
| Users | User identity, credentials and role |
| Matches | Match metadata and current state |
| Balls | Persisted delivery events and sequence numbers |
| Predictions | User predictions and scoring |
| Chat messages | Persisted fan messages |

The actual database schema is maintained through Flyway migrations.

### Ball Persistence

Each delivery records information such as:

- Match ID.
- Innings.
- Sequence number.
- Over and ball number.
- Batter and bowler.
- Batter runs and extras.
- Total delivery runs.
- Legal-delivery status.
- Wicket information.
- Commentary.
- Creation timestamp.

The ball sequence is monotonically increasing within a match.

## 5. Cricket Scoring Rules

- An over consists of six legal deliveries.
- Wides and no-balls do not increment the legal-ball count.
- Byes and leg-byes normally count as legal deliveries.
- Total runs include batter runs and applicable extras.
- Wickets are derived from wicket events.
- Overs are represented using completed overs and legal balls in the current over.
- Run rate is calculated using total runs divided by legal overs bowled.
- Zero legal deliveries must be handled without division by zero.

For example, 7 overs and 3 legal deliveries are displayed as `7.3`, not as a decimal representation of 7.5.

## 6. WebSocket Replay and Reconnection

Reliable reconnect behaviour is important because clients may temporarily lose connectivity.

The frontend maintains the highest successfully processed ball sequence.

On reconnect, it supplies that sequence through the `since` parameter.

The backend:

1. Receives the match ID and last processed sequence.
2. Retrieves persisted deliveries with a higher sequence.
3. Orders the replay by sequence.
4. Sends missed deliveries to the reconnecting client.
5. Registers the client for subsequent live delivery events.
6. Continues broadcasting new deliveries.

The frontend deduplicates events using their sequence numbers.

This approach allows a disconnected client to recover missed deliveries without restarting the match view.

The implementation was manually tested by disconnecting a browser while other clients continued receiving deliveries and verifying that the disconnected browser caught up after reconnecting.

## 7. Prediction Processing

A prediction is associated with a match, innings, user and target over.

Supported buckets:

| Bucket | Predicted runs |
|---|---|
| 0–5 | 0 to 5 |
| 6–10 | 6 to 10 |
| 11+ | 11 or more |

The system validates prediction submissions and locks predictions when the target over begins.

Once the over is completed, the actual runs are mapped to a bucket and compared against the prediction.

Points are awarded according to the prediction scoring rules implemented by the backend.

The resulting points contribute to the leaderboard.

Production testing covered prediction submission, locking, completion, score comparison and leaderboard updates.

## 8. Chat and Safety

Chat processing takes place on the backend rather than relying on frontend-only checks.

The processing flow is:

```mermaid
flowchart TD
    A[Incoming Chat Message]
    B[Authentication and Role Check]
    C[Request Validation]
    D[Rate Limit Check]
    E[Keyword Moderation]
    F[Persist Message]
    G[WebSocket Broadcast]
    R[Reject Request]

    A --> B
    B -->|Valid| C
    B -->|Invalid| R
    C -->|Valid| D
    C -->|Invalid| R
    D -->|Allowed| E
    D -->|Limited| R
    E -->|Accepted| F
    E -->|Blocked| R
    F --> G
```

Current safeguards include:

- Authenticated fan access.
- Message length validation.
- Server-side rate limiting.
- Case-insensitive blocked-word detection.
- Persistence only after moderation succeeds.
- Real-time broadcasting of accepted messages.

The current keyword filter is a lightweight baseline. It does not provide comprehensive semantic abuse detection, context-aware moderation or advanced AI moderation.

## 9. Reliability and Scaling

### Current Deployment

The application is deployed using:

- Netlify for the React frontend.
- Render for the Spring Boot backend.
- Neon for PostgreSQL.

The current deployment is designed as a single-backend-instance demonstration environment.

The free Render service may sleep after inactivity.

### Current Trade-offs

- PostgreSQL provides persistent match state.
- WebSocket connections are handled by the backend instance.
- Chat rate limiting uses in-memory state.
- No distributed pub/sub infrastructure is currently required for the single-instance deployment.
- Synthetic match data keeps the demonstration independent of an external cricket data provider.

### Scaling Towards 100,000 Fans

The first likely bottlenecks would include:

1. WebSocket connection capacity per backend instance.
2. CPU and network overhead from broadcasting every delivery.
3. Database read pressure from scorecard and history requests.
4. Concurrent chat and prediction traffic.
5. Memory usage and connection management.

A scaled architecture could introduce:

- Multiple stateless API and WebSocket instances.
- Redis or another shared pub/sub layer.
- Shared distributed rate limiting.
- Connection-aware load balancing.
- Database connection pooling and read replicas.
- Caching of frequently requested scorecard data.
- Backpressure and observability.
- Horizontal scaling and load testing.

The current 50-client demonstration test is not proof of 100,000-client capacity.

## 10. Security

Security controls include:

- BCrypt password hashing.
- JWT bearer authentication.
- Backend-enforced authorization.
- Restricted administrator operations.
- Request validation.
- Chat message length limits.
- Server-side chat rate limiting.
- Moderation before message persistence and broadcasting.
- Externalized database credentials and security secrets.

Production secrets must never be committed to source control.

## 11. Testing and Verification

The project has undergone automated and manual verification.

### Backend

The backend test run completed with:

- 16 tests executed.
- 0 failures.
- 0 errors.
- 0 skipped.

Tests include Ask Match classification, chat moderation, rate limiting and application context loading.

### Frontend

- ESLint passed.
- Production build passed.

### Production

Manually verified:

- Authentication and authorization flows.
- Live scorecard and ball feed.
- Batting pair and over statistics.
- WebSocket delivery.
- Reconnect replay.
- Predictions and leaderboard.
- Chat moderation and rate limiting.
- Persistent chat and real-time broadcast.
- Ask Match supported questions.
- Unsupported-question fallback.
- Prompt-injection-style fabrication rejection.

### WebSocket Load Test

A custom Node.js script tested 50 simultaneous WebSocket clients.

Two consecutive runs passed the test's delivery-completeness and one-second client-to-client arrival-spread criteria.

This is a controlled test of the deployed demonstration environment, not a formal capacity benchmark.

---

**Architecture principle:** Persist match facts first, deliver live events reliably, and keep AI-assisted interaction grounded in verified application data.
