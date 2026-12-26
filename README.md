
# Krikbuzz Live

**A mobile-first, real-time cricket match centre** built for the AccioJob India AI Open — Round 2 (Full Stack Developer).

- **Live application:** https://chipper-syrniki-62ff89.netlify.app
- **Backend API:** https://krikbuzz-backend-tygn.onrender.com
- **Repository:** https://github.com/Nilanjan940/krikbuzz-live

---

## Project Overview

Krikbuzz Live provides a real-time cricket experience with live scorecards, ball-by-ball updates, match interaction, predictions, leaderboards and fan chat.

The application uses a Spring Boot backend, PostgreSQL persistence, WebSocket-based live delivery and a responsive React frontend.

The deployed `demo` match uses a continuously running simulator that generates synthetic cricket deliveries for demonstration and testing.

**Note:** The demo match is simulator-driven and does not represent actual live cricket data from an external provider.

## Features

### 1. Live Match Centre

- Live innings score, wickets, overs and run rate.
- Ball-by-ball delivery feed.
- Batter and bowler statistics.
- Over-by-over history.
- Current striker and non-striker.
- Persisted, monotonically increasing ball sequence numbers.

### 2. Real-time Updates

- WebSocket endpoint at `/ws`.
- Live delivery broadcasting.
- Sequence-based reconnect replay using the last received sequence.
- Duplicate delivery protection on the frontend.
- Reconnection and missed-delivery recovery.

### 3. Authentication and Authorization

- Fan registration and login.
- JWT-based authentication.
- BCrypt password hashing.
- Server-side role enforcement.
- Admin-only match simulation controls.

Public registration cannot be used to grant administrator privileges.

### 4. Predictions and Leaderboard

- Over-run prediction buckets: `0–5`, `6–10`, and `11+`.
- Prediction submission and locking.
- Prediction history.
- Scoring after the relevant over completes.
- Leaderboard with accumulated points.

### 5. Fan Chat

- Persistent chat messages.
- WebSocket-based message broadcasting.
- Server-side rate limiting: five messages per user per ten-second window.
- Keyword-based content moderation.
- Maximum message length of 500 characters.
- Authentication and fan-role checks.

### 6. Ask the Match

- Answers supported questions using database-derived match information.
- Supports current score, wickets, overs, run rate, batting pair and latest-over runs.
- Rejects unsupported questions.
- Rejects explicit instructions requesting fabricated match information.
- Uses deterministic database-backed answers for supported factual questions.

### 7. Additional Features

- Match history and structured filtering.
- Responsive mobile-first interface.
- Desktop sidebar and mobile bottom navigation.
- Match lifecycle and format-related data modelling.

---

## Technology Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot |
| Security | Spring Security, JWT, BCrypt |
| Persistence | PostgreSQL, Spring JDBC / JPA |
| Database migrations | Flyway |
| Real-time communication | Spring WebSocket |
| Frontend | React, TypeScript |
| Build tooling | Vite |
| Styling | Tailwind CSS |
| Backend testing | JUnit 5, Spring Boot Test, H2 |
| Backend hosting | Render |
| Database hosting | Neon PostgreSQL |
| Frontend hosting | Netlify |

## Architecture

Krikbuzz Live follows a **modular-monolith architecture**.

The Spring Boot application handles REST APIs, authentication, match operations, simulator execution, prediction processing, chat and WebSocket delivery.

PostgreSQL stores persistent application data.

The React frontend uses REST for queries and commands and WebSockets for live events.

See [ARCHITECTURE.md](ARCHITECTURE.md) for the detailed architecture, data flow, reconnect design, security and scaling considerations.

## API Overview

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/health` | Backend health check |
| POST | `/api/auth/signup` | Fan registration |
| POST | `/api/auth/login` | Authentication |
| GET | `/api/matches` | List matches |
| GET | `/api/matches/{id}/balls?since={seq}` | Retrieve deliveries after a sequence |
| GET | `/api/matches/{id}/scorecard` | Retrieve match scorecard |
| WS | `/ws?matchId={id}&since={seq}` | Replay and live delivery stream |
| POST | `/api/matches/{id}/predictions` | Submit a prediction |
| GET | `/api/matches/{id}/leaderboard` | Retrieve leaderboard |
| GET | `/api/matches/{id}/chat` | Retrieve chat history |
| POST | `/api/matches/{id}/chat` | Send a chat message |
| POST | `/api/matches/{id}/ask` | Ask a match-related question |
| POST | `/api/matches/{id}/simulate` | Admin-only simulation control |

Protected operations require authentication and applicable server-side authorization.

---

## Local Development

### Prerequisites

- Java 21
- Node.js 22 or a compatible supported version
- PostgreSQL
- Git

### Clone the Repository

```bash
git clone https://github.com/Nilanjan940/krikbuzz-live.git
cd krikbuzz-live
```

### Backend Setup

Configure the database connection and application settings using the environment variables expected by the backend configuration.

Never commit real database credentials, JWT secrets or provider keys.

From the repository root, run:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

### Frontend Setup

Open another terminal:

```powershell
cd frontend
npm install
npm run dev
```

Configure the frontend API and WebSocket base URLs through Vite environment variables:

```env
VITE_API_BASE_URL=http://localhost:8080
VITE_WS_BASE_URL=ws://localhost:8080
```

Refer to the backend configuration and environment examples in the repository for the exact database and security settings.

---

## Production Deployment

| Component | Platform |
|---|---|
| Frontend | Netlify |
| Backend | Render |
| PostgreSQL | Neon |

- **Live application:** https://chipper-syrniki-62ff89.netlify.app
- **Backend:** https://krikbuzz-backend-tygn.onrender.com

The production frontend communicates with the backend using HTTPS and secure WebSockets.

The free Render service may sleep after inactivity, so the first request after an idle period can take longer.

## Testing and Verification

### Backend Automated Tests

The backend test suite completed successfully:

- 16 tests executed.
- 0 failures.
- 0 errors.
- 0 skipped.

Coverage includes Ask Match question classification, chat moderation, rate limiting and application context loading.

### Frontend Checks

- ESLint verification passed.
- Production frontend build passed.

### Production Verification

The following were manually tested against the deployed application:

- Fan registration/login and role-restricted functionality.
- Live scorecard and ball feed.
- WebSocket delivery and reconnect replay.
- Prediction submission, locking and scoring.
- Leaderboard updates.
- Chat persistence and real-time broadcasting.
- Chat moderation and rate limiting.
- Ask Match supported and unsupported questions.
- Prompt-injection-style fabrication request handling.

### WebSocket Load Test

A custom Node.js load-test script was used to connect 50 simultaneous WebSocket clients.

Two consecutive runs passed the test's delivery-completeness and one-second client-to-client arrival-spread criteria.

This is a controlled demonstration test, not a benchmark proving capacity for 100,000 concurrent users or absolute server-to-client latency.

---

## Security and Design Considerations

- Passwords are hashed using BCrypt.
- JWT authentication is used for protected operations.
- Authorization is enforced on the backend.
- Public signup cannot grant administrator privileges.
- Chat messages are validated and rate-limited server-side.
- Moderation is keyword-based and should not be interpreted as comprehensive AI moderation.
- Match answers are grounded in stored data for supported question types.
- Secrets and database credentials must remain outside source control.

## Current Limitations

- The demo match uses synthetic simulator-generated data, not a live external cricket data provider.
- The free Render service may sleep after inactivity.
- Chat rate limiting uses in-memory state and is not shared across multiple backend instances.
- Keyword moderation does not provide semantic abuse detection or comprehensive AI moderation.
- The current WebSocket deployment is designed for a single backend instance.
- Large-scale deployment would require shared messaging, horizontal scaling, observability and additional load testing.

## Repository Structure

```text
krikbuzz-live/
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/krikbuzz/
│   │   │   └── resources/
│   │   └── test/
│   ├── scripts/
│   └── pom.xml
├── frontend/
│   ├── src/
│   ├── public/
│   └── package.json
├── README.md
└── ARCHITECTURE.md
```

## Future Improvements

- Shared Redis/pub/sub infrastructure for multi-instance WebSocket delivery.
- Distributed chat rate limiting.
- More advanced semantic moderation.
- Integration with an external live cricket data provider.
- Expanded automated integration and authorization tests.
- Performance monitoring and production observability.
- Horizontal scaling and high-concurrency load testing.

---

## Evaluator Access

No pre-seeded test credentials are required.

Evaluators can:

1. Open the [live application](https://chipper-syrniki-62ff89.netlify.app).
2. Register a new FAN account.
3. Log in using the registered credentials.
4. Explore the live demo match, predictions, leaderboard, fan chat and Ask Match.

Administrative operations are protected by server-side role authorization and are not available through public fan registration.

## AI Usage Log

AI-assisted development tools were used during development to support:

- Reviewing implementation approaches and application architecture.
- Debugging and improving backend and frontend code.
- Developing and refining automated tests.
- Reviewing API behaviour, input validation and security considerations.
- Preparing technical documentation.

AI-generated suggestions were reviewed, adapted and tested against the application. Feature descriptions and verification results reflect implemented and tested behaviour, not unverified AI-generated claims.

Ask Match currently uses deterministic, database-backed question handling for supported factual queries rather than relying on a language model to generate match statistics.

---

**Krikbuzz Live — Bringing every ball closer to the fan.**
