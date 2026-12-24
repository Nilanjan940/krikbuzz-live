# Krikbuzz Live

A mobile-first live cricket match centre built for the AccioJob India AI Open — Round 2 (Full Stack Developer).

> **Project status:** Initial documentation and repository scaffold. Features are not marked complete until implemented and tested against the required API contract.

## MVP goals

- Live `demo` match with a persisted, monotonically increasing ball sequence.
- Live scoreboard and ball-by-ball feed.
- WebSocket delivery and ordered reconnect replay using the last received sequence.
- Fan/admin authentication with server-enforced roles.
- Over-run predictions, locking, scoring and leaderboard.
- Realtime fan chat with rate limiting and AI moderation.
- Asynchronous, ball-data-grounded commentary and database-grounded Ask the Match.
- Responsive, accessible mobile-first interface.

## Planned technology

- **Backend:** Java 21, Spring Boot, Spring Security, Spring Data JPA, Spring WebSocket.
- **Database:** PostgreSQL with Flyway migrations.
- **Frontend:** React, Vite, TypeScript and Tailwind CSS.
- **Authentication:** JWT and BCrypt password hashing.
- **AI:** A free-tier LLM API where available, with deterministic fallbacks so core match functionality remains usable when the provider is unavailable.

The implementation may be adjusted if a simpler approach is needed to meet the deadline while preserving the required API contract.

## Required API contract

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/health` | Health check; returns `{ "status": "ok" }` |
| POST | `/api/auth/signup` | Create a fan account |
| POST | `/api/auth/login` | Log in and return a bearer token |
| GET | `/api/matches` | List matches, including `demo` |
| GET | `/api/matches/{id}/balls?since={seq}` | Return all balls with sequence greater than `seq` |
| WS | `/ws?matchId={id}&since={seq}` | Ordered replay followed by live ball events |
| POST | `/api/matches/{id}/predictions` | Submit one over prediction |
| GET | `/api/matches/{id}/leaderboard` | Read prediction rankings |
| POST | `/api/matches/{id}/chat` | Send a chat message |
| POST | `/api/matches/{id}/ask` | Ask a question grounded in stored match data |
| POST | `/api/matches/{id}/simulate` | Admin-only simulator control |

All protected endpoints must validate the bearer token and enforce roles on the server. Keep the endpoint paths and request/response shapes compatible with the challenge statement.

## Local development

Local setup instructions will be added after the backend and frontend scaffolds are created. See [`.env.example`](.env.example) for the environment-variable names; never commit real credentials.

## Test accounts

Add working demo credentials here only after they have been created in the deployed application. Do not commit real personal passwords.

- Admin: _to be configured_
- Fan: _to be configured_

## Feature status

| Area | Status |
|---|---|
| Repository documentation | Completed |
| Authentication and roles | Implemented; further authorization testing pending |
| Ball persistence and scoring | Implemented |
| Simulator | Implemented and locally verified |
| WebSocket broadcast and replay | Implemented; reconnect testing pending |
| Predictions and leaderboard | Implemented; scoring edge-case testing pending |
| Chat and moderation | Implemented; end-to-end testing pending |
| AI commentary and Ask the Match | Implemented; response quality and fallback testing pending |
| Responsive frontend | Implemented; further device and interaction testing pending |
| Match history and filtering | Implemented |
| Match lifecycle management | Implemented |
| T20, ODI and Test format support | Implemented in the data model |
| Deployment and contract tests | Pending |

### Completed Development Milestones

- [x] Spring Boot backend and PostgreSQL integration.
- [x] Flyway database migrations through V6.
- [x] Match listing, scorecards and ball-by-ball data.
- [x] Match creation, start and abandonment endpoints.
- [x] Match history API with structured filters.
- [x] Persisted ball simulation for eligible live matches.
- [x] Sequence-based WebSocket replay.
- [x] Prediction submission and leaderboard APIs.
- [x] Chat endpoints with rate limiting and moderation services.
- [x] AI commentary and Ask Match integration.
- [x] Responsive scoreboard interface.
- [x] Collapsible desktop sidebar.
- [x] Mobile bottom navigation.
- [x] Frontend production build verified.

### Remaining Verification

- [ ] Comprehensive backend unit and integration tests.
- [ ] Verify authorization across protected endpoints.
- [ ] Test WebSocket reconnect and replay scenarios.
- [ ] Validate complete T20, ODI and Test match lifecycles.
- [ ] Test prediction scoring and leaderboard edge cases.
- [ ] Test AI provider failures, timeouts and fallback behaviour.
- [ ] Complete mobile, tablet and desktop testing.
- [ ] Accessibility and performance review.
- [ ] Deployment and live application verification.
- [ ] Final challenge API contract verification.

Update this section as additional features are tested and verified.