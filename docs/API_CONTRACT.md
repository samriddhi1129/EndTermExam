# REST API Contract (Part 1)

All endpoints (except `/api/auth/login`, `/actuator/health`, and OpenAPI docs) require:
```http
Authorization: Bearer <accessToken>
```

## Standard Envelopes

### Success (`ApiResponse<T>`)
```json
{
  "success": true,
  "message": "Optional status message",
  "data": {},
  "timestamp": "2026-12-03T12:00:00Z"
}
```

### Paginated Data (`PagedResponse<T>` inside `data`)
```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "last": true
}
```

### Error (`ApiErrorResponse`)
```json
{
  "success": false,
  "status": 400,
  "error": "VALIDATION_ERROR",
  "message": "Request validation failed",
  "path": "/api/exams",
  "fieldErrors": {
    "title": "Exam title is required"
  },
  "timestamp": "2026-12-03T12:00:00Z"
}
```

---

## Endpoints

### Authentication
- **`POST /api/auth/login`** (Public)
  - Body: `{ "identifier": "username-or-email", "password": "..." }`
  - `200 OK`: `{ accessToken, tokenType: "Bearer", expiresInMs, user }`
  - `401 Unauthorized`: Invalid credentials or inactive account.
- **`GET /api/auth/me`** (Authenticated)
  - `200 OK`: Current user profile `{ id, username, email, fullName, role, active }`.

### Examinations
- **`POST /api/exams`** (`ADMIN`)
  - Body: `{ title, description?, startTime, endTime, duration, status?, proctorIds? }`
  - `201 Created`: `ExamResponse`
- **`GET /api/exams?status=&page=0&size=20&sort=startTime,desc`** (Authenticated)
  - `ADMIN`: All exams; `PROCTOR`: Authorized exams only; `CANDIDATE`: Assigned exams only.
  - `200 OK`: `PagedResponse<ExamResponse>`
- **`GET /api/exams/{id}`** (Authenticated, scoped by role)
  - `200 OK`: `ExamResponse` (`403` for unassigned candidate or unauthorized proctor).
- **`PATCH /api/exams/{id}`** (`ADMIN`)
  - Body (all optional): `{ title?, description?, startTime?, endTime?, duration?, status?, proctorIds? }`
  - `200 OK`: Updated `ExamResponse`.
- **`DELETE /api/exams/{id}`** (`ADMIN`)
  - Soft-deactivates the exam (`status = DEACTIVATED`).
  - `200 OK`: Updated `ExamResponse`.

### Assignments
- **`POST /api/exams/{id}/assignments`** (`ADMIN`)
  - Body: `{ "candidateId": "<uuid>" }`
  - `201 Created`: `ExamAssignmentResponse` (`409` if already assigned, `400` if user is not an active `CANDIDATE`).
- **`GET /api/exams/{id}/assignments?page=0&size=20`** (`ADMIN`, authorized `PROCTOR`)
  - `200 OK`: `PagedResponse<ExamAssignmentResponse>` (`403` for unauthorized proctor or candidate).

### Sessions
- **`POST /api/sessions`** (`CANDIDATE`)
  - Body: `{ "examId": "<uuid>" }`
  - Requires active exam within `[startTime, endTime]` and non-revoked assignment.
  - `201 Created`: `SessionResponse` (`409` if active session already exists, `403` if unassigned).
- **`GET /api/sessions/{id}`** (`ADMIN`, authorized `PROCTOR`, or owning `CANDIDATE`)
  - `200 OK`: `SessionResponse` (`403` if candidate accesses another candidate's session).
- **`GET /api/sessions/{id}/timeline`** (`ADMIN`, authorized `PROCTOR`)
  - `200 OK`: `SessionTimelineResponse` containing ordered `signals` and `flags` with review history.

### Flags & Reviews
- **`GET /api/exams/{id}/flags?status=&severity=&page=0&size=20`** (`ADMIN`, authorized `PROCTOR`)
  - `200 OK`: `PagedResponse<FlagResponse>`
- **`PATCH /api/flags/{id}/review`** (`ADMIN`, authorized `PROCTOR`)
  - Body: `{ "reviewNotes": "...", "reviewOutcome": "REQUIRES_FOLLOW_UP", "status": "UNDER_REVIEW" }`
  - `200 OK`: Updated `FlagResponse` with appended `ReviewResponse` entry.
