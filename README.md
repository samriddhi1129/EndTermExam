# Browser Overlay Detection Dashboard — Backend (Part 1)

Controlled demonstration examination platform backend built with **Java 21** and **Spring Boot 3.3.6**.
This service establishes the core domain model, PostgreSQL schema, JWT-based authentication & role-based authorization, and REST APIs for Parts 2, 3, and 4 to extend.

> **Review-Cue Philosophy & Privacy Boundaries**
> - Detection flags are **review cues** requiring human proctor review—never automated proof of misconduct.
> - This platform **never collects** screenshots, keystrokes, clipboard contents, browsing history, OS metadata, or browser extension lists.
> - Part 2 introduces first-party page-integrity signal ingestion and scoring on top of this foundation.

---

## Architecture Overview

```text
src/main/java/com/overlayguard/backend/
├── config/          # SecurityConfig, OpenApiConfig, DataSeeder
├── controller/      # REST endpoints (Auth, Exam, ExamAssignment, Session, Flag)
├── dto/             # Versioned request/response records & ApiResponse/PagedResponse
├── entity/          # JPA entities (User, Exam, ExamAssignment, Session, Signal, Flag, Review)
│   └── enums/       # Role, ExamStatus, AssignmentStatus, SessionStatus, SignalType, Severity, FlagStatus, ReviewOutcome
├── exception/       # Centralized GlobalExceptionHandler & domain exceptions
├── mapper/          # EntityMapper (DTO conversions without N+1 lazy loads)
├── repository/      # Spring Data JPA repositories with @EntityGraph optimizations
├── security/        # HS256 JwtService, JwtAuthenticationFilter, UserDetails, SecurityUtils
├── service/         # Business logic & @Transactional boundaries
└── validation/      # Custom Bean Validation (@ValidExamTimeRange)
```

---

## Database Schema & Entity Relationships

PostgreSQL DDL is provided in [`src/main/resources/db/migration/V1__initial_schema.sql`](src/main/resources/db/migration/V1__initial_schema.sql).

### Entities & Relationships

1. **`User` (`users`)** — Platform accounts with `Role` (`ADMIN`, `PROCTOR`, `CANDIDATE`) and BCrypt `passwordHash`.
2. **`Exam` (`exams`)** — Examination schedule, duration (minutes), `ExamStatus` (`DRAFT`, `SCHEDULED`, `ACTIVE`, `COMPLETED`, `DEACTIVATED`), `createdBy` (`ManyToOne -> User`), and `authorizedProctors` (`ManyToMany` via `exam_proctors`).
3. **`ExamAssignment` (`exam_assignments`)** — Links `Exam` (`ManyToOne`) and candidate `User` (`ManyToOne`) with unique constraint `(exam_id, candidate_id)` and `AssignmentStatus`.
4. **`Session` (`exam_sessions`)** — Candidate examination attempt linked to `Exam` (`ManyToOne`) and candidate `User` (`ManyToOne`), tracking `startedAt`, `endedAt`, `SessionStatus`, and `cumulativeScore` (updated by Part 2).
5. **`Signal` (`signals`)** — First-party page-integrity event linked to `Session` (`ManyToOne`), with `SignalType`, `Severity`, JSONB-compatible `metadata`, `timestamp` (`signal_timestamp`), and `batchId`.
6. **`Flag` (`flags`)** — Review cue linked to `Session` (`ManyToOne`) and `Exam` (`ManyToOne`), with `score`, `Severity`, and `FlagStatus` (`OPEN`, `UNDER_REVIEW`, `DISMISSED`, `CONFIRMED_CUE`, `ESCALATED`).
7. **`Review` (`reviews`)** — Audit entry linked to `Flag` (`ManyToOne`) and reviewer `User` (`ManyToOne`), recording `reviewNotes`, `ReviewOutcome`, and `reviewedAt`.

---

## Authentication & Role-Based Authorization

Stateless **JWT Bearer** authentication (`Authorization: Bearer <token>`) using HMAC-SHA256 (`HS256`) and `BCryptPasswordEncoder`.

| Role | Capabilities |
| :--- | :--- |
| **`ADMIN`** | Create, edit, and deactivate exams; assign candidates; authorize proctors (`proctorIds`); view all exams, assignments, sessions, timelines, and flags; review flags. |
| **`PROCTOR`** | View exams they are authorized to monitor; view assigned candidates, sessions, flags, and timelines for authorized exams; review flags and add notes. |
| **`CANDIDATE`** | View exams assigned to them; start their own session during the active window; view only their own session. Blocked from monitoring/timeline/flag APIs. |

---

## Required Environment Variables

| Variable | Default (Dev/Local) | Description |
| :--- | :--- | :--- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/overlay_detection` | PostgreSQL JDBC connection URL |
| `DB_USERNAME` | `postgres` | Database username |
| `DB_PASSWORD` | `postgres` | Database password |
| `JPA_DDL_AUTO` | `validate` | Hibernate DDL mode (`validate` for prod with DDL applied; `update` if auto-creating) |
| `JWT_SECRET` | *(dev fallback only)* | **Required in production**: >= 32-byte secret for HS256 JWT signing |
| `JWT_EXPIRATION_MS` | `3600000` | JWT validity duration in milliseconds (default 1 hour) |
| `JWT_ISSUER` | `overlay-detection-backend` | JWT `iss` claim |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173` | Comma-separated allowed frontend origins |
| `APP_SEED_ENABLED` | `false` | Set `true` (or use `dev` profile) to seed demo users |
| `SCORING_MAX_BATCH_SIZE` | `50` | Maximum signals accepted per batch (`POST /api/sessions/{id}/signals`) |
| `SCORING_FLAG_THRESHOLD` | `50.0` | Cumulative session score required to create/update a review-cue flag |
| `SCORING_MEDIUM_THRESHOLD` | `25.0` | Score threshold for `MEDIUM` severity |
| `SCORING_HIGH_THRESHOLD` | `50.0` | Score threshold for `HIGH` severity |
| `SCORING_CRITICAL_THRESHOLD` | `100.0` | Score threshold for `CRITICAL` severity |
| `SERVER_PORT` | `8080` | HTTP server port |

---

## Running the Backend

### Option 1: Quick Local Demo (H2 PostgreSQL-compatibility mode, seeded demo users)
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```
Demo credentials seeded when `dev` profile is active:
- Admin: `admin` / `AdminPass123!`
- Proctor: `proctor1` / `ProctorPass123!`
- Candidate: `candidate1` / `CandidatePass123!`

### Option 2: PostgreSQL
1. Apply [`src/main/resources/db/migration/V1__initial_schema.sql`](src/main/resources/db/migration/V1__initial_schema.sql) to your PostgreSQL database.
2. Export environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`).
3. Start the application:
```bash
mvn spring-boot:run
```

### Swagger / OpenAPI Documentation
Once running, interactive API docs are available at:
- `GET /swagger-ui.html`
- `GET /v3/api-docs`

### Running Tests
```bash
mvn test
node --test frontend/monitoring/test/*.test.mjs
```

---

## Part 2 Extensions: Signal Detection, Scoring & WebSockets

- **Browser Monitoring Module (`frontend/monitoring/`):**
  - `createVisibilityMonitor`: Page Visibility API (`VISIBILITY_HIDDEN` / `VISIBILITY_VISIBLE`).
  - `createOverlayMonitor`: Scoped `MutationObserver` on the exam container only, ignoring `[data-overlay-monitor-ui="true"]` and benign DOM/timer/progress updates while detecting fixed, fullscreen, high `z-index` overlays and injected iframes.
  - `createSignalBatcher`: In-memory buffer (`maxBatchSize`, `flushIntervalMs`, `maxBufferSize`, duplicate suppression, exponential backoff retries, `keepalive` termination flush).
  - `MONITORING_NOTICE_CONTENT` / `createMonitoringNoticeElement`: Visible disclosure stating signals collected, review purpose, proctor review, and non-punitive review-cue disclaimer.
- **Database Migration:** [`V2__part2_signal_dedup.sql`](src/main/resources/db/migration/V2__part2_signal_dedup.sql) adds `client_event_id` uniqueness per session.
- **WebSocket/STOMP:** `/ws` and `/ws-sockjs` authenticate JWT on `CONNECT` and authorize `/topic/exams/{id}/flags` subscriptions via `StompAuthChannelInterceptor` + `ExamAuthorizationService`.

---

## Guidance for Contributors (Parts 3 and 4)

- **Part 3 (Frontend Dashboard):** Import `createExamIntegrityMonitor` from `frontend/monitoring/src/index.js` for the candidate exam view, and subscribe to `/topic/exams/{examId}/flags` via STOMP (`Authorization: Bearer <token>` in `CONNECT` headers) for the proctor live review dashboard. All REST endpoints wrap payloads in `ApiResponse<T>` (`{ success, message, data, timestamp }`), paginate with `PagedResponse<T>`, and return `ApiErrorResponse` on errors.
- **Part 4 (Demo / E2E / Verification):** Use `dev` profile or `Test` fixtures; follow the review-cue wording in UI/docs.
