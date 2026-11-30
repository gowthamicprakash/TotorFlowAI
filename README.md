# TutorFlow AI

**An AI-powered business management assistant for teachers and educational academies.**

TutorFlow AI is an intelligent assistant designed to help teachers and academy owners manage their teaching businesses through natural voice interactions and an intuitive dashboard.

Instead of navigating multiple screens and manually managing everyday administrative activities, teachers can interact with an AI voice assistant to manage their business more efficiently.

---

## 🚀 Project Vision

Our vision is to simplify the day-to-day operations of teaching businesses by bringing AI-powered assistance into a single application.

TutorFlow AI aims to become a smart business management companion for independent teachers, tutors, and educational academies.

The platform focuses on making business management accessible through natural conversations, reducing repetitive administrative work and allowing teachers to focus more on teaching.

## 🎯 MVP Scope

The initial MVP focuses on two primary components:

### 1. AI Voice Assistant

An integrated AI assistant that allows teachers to interact with the application using natural voice conversations.

Key objectives:

- Voice-based interaction with the AI assistant.
- Understand teacher instructions in natural language.
- Help teachers manage their business operations.
- Provide conversational responses.
- Make everyday business management easier through AI.

### 2. Teacher Dashboard

A centralized dashboard that provides teachers with an overview of their business.

Key objectives:

- View important business information.
- Access and manage available business features.
- Navigate between the dashboard and AI assistant.
- View relevant business information in an organized interface.

### Application Navigation

The application will provide two primary experiences:

- **AI Assistant:** The primary interaction interface after login.
- **Dashboard:** Accessible through a dedicated navigation icon.

Teachers can easily switch between the AI assistant and dashboard.

## 👤 User Onboarding

The initial registration process will collect essential information about the teaching business.

**Required registration information:**
- Business / Academy Name
- Teaching Category (Tuition, Dance, Music, Yoga, etc.)

Additional business information can be collected and updated after registration.

Examples:
- Branch details
- Branch locations
- Contact information
- Other business-related details

This approach keeps the initial registration process simple and easy.

## 🌍 Language Support

**Initial MVP language:** English.

The first version will focus on delivering a complete English-language experience across the application and AI assistant.

Support for additional languages and multilingual conversations can be introduced in future versions.

## 🏗️ Product Architecture

TutorFlow AI is planned as a standalone web application with an integrated AI assistant.

The application will contain:

- User Registration and Authentication
- AI Voice Assistant Interface
- Teacher Dashboard
- Business Information Management
- AI-powered Business Operations

The AI assistant will be accessible directly within the application. No separate Telegram bot is required.

## 🛠️ Technology Stack

The technology stack will be finalized during the implementation phase.

The architecture will be designed with scalability, maintainability, security, and future feature expansion in mind.

## 🗺️ Development Roadmap

### Phase 1 – MVP

- [x] Project initialization and application setup
- [x] User registration and authentication
- [x] Business / Academy registration
- [x] Teaching category selection
- [ ] AI voice assistant integration (text chat is implemented; voice input pending)
- [x] Conversational interaction
- [x] Teacher dashboard
- [x] Dashboard and assistant navigation
- [x] Business information management
- [x] English-language support
- [ ] Testing and MVP deployment (automated backend tests are in place; deployment pending)

### Phase 2 – Enhancements

- [x] Additional business management capabilities (student lifecycle and transfers — backend)
- [x] Branch management enhancements (backend)
- [x] Improved AI capabilities (backend)
- [ ] Multilingual support
- [ ] Improved voice interaction experience

### Phase 3 – Student Experience

- [ ] Student dashboard
- [ ] Student-facing AI capabilities
- [ ] Teacher-student interaction features
- [ ] Additional academy management capabilities

*The roadmap is subject to change as the product evolves.*

## 🎯 Target Users

TutorFlow AI is designed for:

- Independent teachers
- Home tutors
- Tuition centres
- Dance academies
- Music academies
- Yoga instructors
- Other educational and training businesses

## 💡 Our Goal

To empower teachers and academy owners with an intelligent AI companion that makes managing their teaching business simpler, smarter, and more efficient.

**Teach more. Manage less. Let AI help.**

---

## 📌 Project Status

**Status:** Phase 1 backend and frontend complete; Phase 2 backend complete.

The Spring Boot backend implements the Phase 1 product requirements: JWT authentication with real logout, onboarding, tenant isolation, a persisted chat-first API, server-side AI orchestration with clarification and explicit confirmation before writes, Flyway migrations, and an automated integration test suite.

Phase 2 extends the same backend without breaking Phase 1: students now have a lifecycle (`ACTIVE` / `WITHDRAWN`) with soft delete, restoration, single and bulk transfers with an audit history, and status-aware searches and counts. Branches gain unique codes, full address fields, archive/restore, active-student counts, and guards that preserve at least one active branch and block archiving branches that still have active students. The assistant understands the new operations and only writes after an explicit confirmation. Every query and tool is scoped to the authenticated teacher.

The React frontend is wired to the Phase 1 API while keeping the MVP design: onboarding, logout that revokes the session, persisted conversations restored across navigation and refresh, clarification and confirmation prompts, student list/find/count cards, dashboard statistics refreshed from the backend, voice input that fills an editable transcript before sending, and an error/retry state that never claims an unsaved write succeeded. The legacy client-side parser (`src/utils/ai.js`) is no longer used by the assistant.

---

## 🛠 Project Structure

- `backend/`: Spring Boot (Java 21, Spring Data JPA, Spring Security, PostgreSQL, Flyway)
- `frontend/`: React + Vite + Tailwind frontend (dashboard and AI assistant)
- `prd1.md`: Phase 1 product requirements
- `prd2.md`: Phase 2 product requirements

---

## ⚙️ Backend Setup

**Requirements:** JDK 21+, PostgreSQL 14+, Maven wrapper (bundled).

```bash
cd backend
./mvnw spring-boot:run
```

The API starts on `http://localhost:8080`. The default database is `jdbc:postgresql://localhost:5432/tutorflow_db`. Create it with:

```sql
CREATE DATABASE tutorflow_db;
```

Flyway applies `V1__baseline_mvp_schema.sql` (idempotent, adopts databases that were previously created by Hibernate), `V2__phase1_profile_conversations.sql`, and `V3__phase2_student_lifecycle_branches.sql` on startup. V3 adds branch codes and statuses, student lifecycle columns, the `student_branch_history` audit table, and supporting indexes. Hibernate runs in `validate` mode; schema changes belong in new migration files under `backend/src/main/resources/db/migration`.

### Configuration

All settings have local defaults and can be overridden with environment variables:

| Variable | Default | Purpose |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | HTTP port |
| `DB_URL` | `jdbc:postgresql://localhost:5432/tutorflow_db` | JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | `postgres` / empty | Database credentials (set `DB_PASSWORD` for your local account) |
| `JWT_SECRET` | local-only placeholder | Signing key for JWT access tokens — set a strong random value anywhere beyond local dev |
| `JWT_EXPIRATION` | `86400000` | Token lifetime in milliseconds |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:3000` | Comma-separated frontend origins |
| `RATE_LIMIT_ENABLED` | `true` | Per-IP limiter for auth and chat routes |
| `RATE_LIMIT_AUTH_PER_MINUTE` | `20` | Auth requests per IP per minute |
| `RATE_LIMIT_CHAT_PER_MINUTE` | `60` | Chat requests per IP per minute |
| `AI_PROVIDER` | `rules` | `rules` (deterministic, no external calls) or `openai` |
| `AI_PROVIDER_BASE_URL` | `https://api.openai.com/v1` | OpenAI-compatible base URL |
| `AI_PROVIDER_API_KEY` | empty | Required when `AI_PROVIDER=openai` |
| `AI_MODEL` | `gpt-4o-mini` | Model used for intent classification |
| `AI_TIMEOUT_SECONDS` | `20` | Provider request timeout |
| `PENDING_ACTION_TTL_MINUTES` | `15` | How long a pending write can be confirmed |
| `DDL_AUTO` | `validate` | Local escape hatch (`update`) — Flyway owns the schema |

With `AI_PROVIDER=rules` the assistant works offline using the built-in parser. With `AI_PROVIDER=openai` only intent classification is delegated to the model; the model never touches the database and every write still runs through allowlisted server tools after an explicit confirmation. `GET /api/v1/chat/status` reports the active provider and whether it is available.

### API Overview

All routes are under `/api/v1` and require `Authorization: Bearer <token>` except register/login.

| Method | Path | Purpose |
| --- | --- | --- |
| `POST` | `/auth/register` | Register a teacher (also creates a "Main Branch") |
| `POST` | `/auth/login` | Obtain an access token |
| `GET` | `/auth/me` | Current teacher profile |
| `POST` | `/auth/logout` | Invalidate all issued tokens for the teacher |
| `GET` | `/onboarding/status` | Onboarding completeness and missing fields |
| `POST` / `PUT` | `/onboarding` | Update profile, business, timezone, and locale |
| `GET` | `/students` | List students (`branchId`, `batchId`, `search`, `status=ACTIVE\|WITHDRAWN\|ALL`; defaults to active only) |
| `GET` | `/students/page` | Paged search (`page`, `size`, `search`, `branchId`, `status`) |
| `GET` | `/students/withdrawn` | List withdrawn students for reporting |
| `GET` / `PUT` | `/students/{id}` | Read or update one student (profile fields and status) |
| `GET` | `/students/{id}/transfers` | Branch transfer history for a student |
| `POST` | `/students` | Create a student in an active branch |
| `POST` | `/students/transfer-bulk` | Move all active students between branches |
| `PATCH` | `/students/{id}/withdraw` | Withdraw a student (optional date and reason) |
| `PATCH` | `/students/{id}/restore` | Restore a withdrawn student (optionally into another branch) |
| `PATCH` | `/students/{id}/transfer` | Transfer an active student to another active branch |
| `GET` / `POST` | `/branches` | List (`status`, `search`) or create branches |
| `GET` / `PUT` | `/branches/{id}` | Read or update a branch (code, name, address fields) |
| `GET` | `/branches/{id}/students` | Students in a branch (`status`, defaults to active) |
| `PATCH` | `/branches/{id}/archive` | Archive a branch (no active students, at least one active branch must remain) |
| `PATCH` | `/branches/{id}/restore` | Reactivate an archived branch |
| `GET` | `/chat/status` | Active AI provider and availability |
| `POST` / `GET` | `/chat/conversations` | Create or list conversations |
| `GET` / `POST` | `/chat/conversations/{id}/messages` | Read history or send a message |
| `POST` | `/ai/execute` | Legacy MVP command endpoint (still supported) |

Chat notes:

- `POST /chat/conversations/{id}/messages` accepts `{ "content": "...", "clientMessageId": "..." }`; resending the same `clientMessageId` returns the original assistant reply instead of duplicating it.
- Responses include `outcome` (`INFO`, `CLARIFICATION`, `CONFIRMATION`, `COMPLETED`, `CANCELLED`, `FAILED`) so the UI can render pending confirmations.
- Add-student requests collect missing fields, summarize the draft, and wait for an explicit yes/no before writing. The same confirmation pattern applies to withdrawals, restores, transfers, bulk transfers, branch creation, branch archiving/restoration, and phone or address updates. Pending actions are bound to the conversation and teacher, serialize their payload, and expire automatically.
- The assistant supports add/find/list/count, withdraw, restore, single and bulk transfer, phone updates, branch listing, branch creation, branch address updates, and branch archive/restore. Ambiguous student names produce a clarification instead of an arbitrary write.
- Dashboard endpoints and chat read the same workspace data; a confirmed chat write is visible through `GET /students` immediately. Default student and branch lists only include active records; use `status=ALL` to include withdrawn students and archived branches.

#### Errors and observability

Errors return JSON with `timestamp`, `status`, `error`, `message`, and `requestId`. Every response also carries an `X-Request-ID` header (the incoming value is reused when present), and logs include the same request ID. Rate-limited calls return `429` with `Retry-After`.

### Tests

```bash
cd backend
./mvnw test
```

The suite runs against in-memory H2 with the `test` profile (`backend/src/test/resources/application-test.properties`) and covers authentication (register, login, logout invalidation, validation, safe 401s), tenant isolation for students, branches, and conversations, the core chat flow (clarification, confirmation, cancellation, dashboard consistency, idempotent replay, provider status), and the Phase 2 behavior: withdrawal/restoration, duplicate and contact validation, transfer history, bulk transfer skip counts, status filtering and pagination, branch code generation and uniqueness, archive guards, active-student counts, tenant isolation for branch students, and assistant-driven withdraw/restore/transfer/archive flows including confirmations and ambiguity handling.


