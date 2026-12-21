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
| Repository documentation | In progress |
| Authentication and roles | Not implemented |
| Ball persistence and scoring | Not implemented |
| Simulator | Not implemented |
| WebSocket broadcast and replay | Not implemented |
| Predictions and leaderboard | Not implemented |
| Chat and moderation | Not implemented |
| AI commentary and Ask the Match | Not implemented |
| Responsive frontend | Not implemented |
| Deployment and contract tests | Not implemented |

Update this table only after testing the corresponding feature.

## AI usage log

Record material AI assistance honestly as development proceeds. Initial entry:

- **2026-12-21:** ChatGPT assisted with interpreting the challenge requirements, prioritising the MVP, and drafting the initial project documentation and architecture outline. The developer is responsible for reviewing, understanding, testing and validating all shipped code.

Add entries for other AI tools, generated code, debugging, and design assistance used during development. Do not claim code was independently authored if AI tools materially generated it.

## Submission checklist

- [ ] Public GitHub repository created after the challenge start time.
- [ ] Live application works in an incognito browser without the developer's laptop running.
- [ ] Live URL remains available through 31 January.
- [ ] Required endpoints and WebSocket contract verified.
- [ ] README and `ARCHITECTURE.md` accurately describe the implementation.
- [ ] `.env.example` contains names/placeholders only; no secrets in files or Git history.
- [ ] Test accounts work and are documented safely.
- [ ] Feature-status table reflects actual tested functionality.
- [ ] AI usage log is complete and truthful.
- [ ] Developer can explain every shipped component in the walkthrough.
