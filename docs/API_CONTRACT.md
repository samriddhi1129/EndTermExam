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
- **`POST /api/sessions/{id}/signals`** (`CANDIDATE`, owning session only)
  - Body (`SignalBatchRequest`):
    ```json
    {
      "batchId": "batch-uuid-optional",
      "signals": [
        {
          "clientEventId": "evt-uuid-optional",
          "signalType": "VISIBILITY_HIDDEN",
          "timestamp": "2026-12-03T10:00:00Z",
          "metadata": { "visibilityState": "hidden" }
        },
        {
          "clientEventId": "evt-uuid-2",
          "signalType": "UNEXPECTED_OVERLAY",
          "timestamp": "2026-12-03T10:00:10Z",
          "metadata": { "elementCategory": "fixed-overlay", "zIndex": 9999 }
        }
      ]
    }
    ```
  - Server-side scoring ignores any client-supplied `severity`/`score`, deduplicates by `batchId` and `clientEventId` (or `(signalType, timestamp)`), rejects prohibited privacy keys (`screenshot`, `keystrokes`, `clipboard`, `history`, `os`, `extensions`, etc.), enforces `app.scoring.max-batch-size` (default `50`), updates `Session.cumulativeScore`, and creates/updates `Flag` when `cumulativeScore >= flagCreation` threshold.
  - `201 Created`: `SignalBatchResponse` (`{ batchId, sessionId, acceptedCount, duplicateCount, cumulativeScore, sessionSeverity, flagTriggered, flagId, flagStatus, ingestedSignals }`)
  - `400 Bad Request`: Empty/oversized batch, non-active session, or prohibited metadata field.
  - `403 Forbidden`: Candidate attempting to submit to another candidate's session, or non-candidate role.
- **`GET /api/sessions/{id}`** (`ADMIN`, authorized `PROCTOR`, or owning `CANDIDATE`)
  - `200 OK`: `SessionResponse` (`403` if candidate accesses another candidate's session).
- **`GET /api/sessions/{id}/timeline`** (`ADMIN`, authorized `PROCTOR`)
  - `200 OK`: `SessionTimelineResponse` containing ordered `signals` and `flags` with review history.

### Real-Time WebSocket / STOMP Events (Part 2)
- **Endpoints:**
  - Native WebSocket STOMP: `ws://<host>/ws`
  - SockJS fallback: `http://<host>/ws-sockjs`
- **STOMP `CONNECT` Header:** `Authorization: Bearer <accessToken>` (required; unauthenticated or invalid JWT connections are rejected).
- **STOMP `SUBSCRIBE` Destination:** `/topic/exams/{examId}/flags`
  - Authorized for `ADMIN` and `PROCTOR` assigned to `{examId}`. Unauthorized proctors and candidates are rejected with a STOMP `ERROR` frame.
- **Broadcast Event (`FlagBroadcastEvent`):**
  ```json
  {
    "examId": "uuid",
    "sessionId": "uuid",
    "flagId": "uuid",
    "signalTypes": ["UNEXPECTED_OVERLAY"],
    "score": 50.0,
    "severity": "HIGH",
    "status": "OPEN",
    "timestamp": "2026-12-03T10:00:11Z",
    "reviewCueOnly": true
  }
  ```

### Flags & Reviews
- **`GET /api/exams/{id}/flags?status=&severity=&page=0&size=20`** (`ADMIN`, authorized `PROCTOR`)
  - `200 OK`: `PagedResponse<FlagResponse>`
- **`PATCH /api/flags/{id}/review`** (`ADMIN`, authorized `PROCTOR`)
  - Body: `{ "reviewNotes": "...", "reviewOutcome": "REQUIRES_FOLLOW_UP", "status": "UNDER_REVIEW" }`
  - `200 OK`: Updated `FlagResponse` with appended `ReviewResponse` entry.
