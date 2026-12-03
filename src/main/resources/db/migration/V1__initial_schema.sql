-- PostgreSQL DDL migration for Browser Overlay Detection Dashboard (Part 1)
-- Compatible with PostgreSQL 14+ and matches JPA entities in com.overlayguard.backend.entity

CREATE TABLE IF NOT EXISTS users (
    id UUID PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    email VARCHAR(160) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    role VARCHAR(24) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_users_role ON users (role);

CREATE TABLE IF NOT EXISTS exams (
    id UUID PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(2000),
    start_time TIMESTAMPTZ NOT NULL,
    end_time TIMESTAMPTZ NOT NULL,
    duration INTEGER NOT NULL CHECK (duration > 0),
    status VARCHAR(24) NOT NULL,
    created_by_id UUID REFERENCES users (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_exams_time_range CHECK (end_time > start_time)
);

CREATE INDEX IF NOT EXISTS idx_exams_status ON exams (status);
CREATE INDEX IF NOT EXISTS idx_exams_start_end_time ON exams (start_time, end_time);
CREATE INDEX IF NOT EXISTS idx_exams_created_by ON exams (created_by_id);

CREATE TABLE IF NOT EXISTS exam_proctors (
    exam_id UUID NOT NULL REFERENCES exams (id) ON DELETE CASCADE,
    proctor_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    PRIMARY KEY (exam_id, proctor_id)
);

CREATE TABLE IF NOT EXISTS exam_assignments (
    id UUID PRIMARY KEY,
    exam_id UUID NOT NULL REFERENCES exams (id) ON DELETE CASCADE,
    candidate_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    assigned_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(24) NOT NULL,
    CONSTRAINT uk_exam_assignment_exam_candidate UNIQUE (exam_id, candidate_id)
);

CREATE INDEX IF NOT EXISTS idx_exam_assignments_exam_id ON exam_assignments (exam_id);
CREATE INDEX IF NOT EXISTS idx_exam_assignments_candidate_id ON exam_assignments (candidate_id);
CREATE INDEX IF NOT EXISTS idx_exam_assignments_status ON exam_assignments (status);

CREATE TABLE IF NOT EXISTS exam_sessions (
    id UUID PRIMARY KEY,
    exam_id UUID NOT NULL REFERENCES exams (id) ON DELETE CASCADE,
    candidate_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    started_at TIMESTAMPTZ NOT NULL,
    ended_at TIMESTAMPTZ,
    status VARCHAR(24) NOT NULL,
    cumulative_score DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_exam_sessions_exam_id ON exam_sessions (exam_id);
CREATE INDEX IF NOT EXISTS idx_exam_sessions_candidate_id ON exam_sessions (candidate_id);
CREATE INDEX IF NOT EXISTS idx_exam_sessions_exam_candidate ON exam_sessions (exam_id, candidate_id);
CREATE INDEX IF NOT EXISTS idx_exam_sessions_status ON exam_sessions (status);

CREATE TABLE IF NOT EXISTS signals (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES exam_sessions (id) ON DELETE CASCADE,
    signal_type VARCHAR(48) NOT NULL,
    severity VARCHAR(24) NOT NULL,
    metadata JSONB,
    signal_timestamp TIMESTAMPTZ NOT NULL,
    batch_id VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_signals_session_id ON signals (session_id);
CREATE INDEX IF NOT EXISTS idx_signals_session_timestamp ON signals (session_id, signal_timestamp);
CREATE INDEX IF NOT EXISTS idx_signals_batch_id ON signals (batch_id);
CREATE INDEX IF NOT EXISTS idx_signals_type_severity ON signals (signal_type, severity);

CREATE TABLE IF NOT EXISTS flags (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES exam_sessions (id) ON DELETE CASCADE,
    exam_id UUID NOT NULL REFERENCES exams (id) ON DELETE CASCADE,
    score DOUBLE PRECISION NOT NULL CHECK (score >= 0),
    severity VARCHAR(24) NOT NULL,
    status VARCHAR(24) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_flags_exam_id ON flags (exam_id);
CREATE INDEX IF NOT EXISTS idx_flags_session_id ON flags (session_id);
CREATE INDEX IF NOT EXISTS idx_flags_exam_status ON flags (exam_id, status);
CREATE INDEX IF NOT EXISTS idx_flags_severity ON flags (severity);

CREATE TABLE IF NOT EXISTS reviews (
    id UUID PRIMARY KEY,
    flag_id UUID NOT NULL REFERENCES flags (id) ON DELETE CASCADE,
    reviewer_id UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    review_notes VARCHAR(2000) NOT NULL,
    review_outcome VARCHAR(48) NOT NULL,
    reviewed_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_reviews_flag_id ON reviews (flag_id);
CREATE INDEX IF NOT EXISTS idx_reviews_reviewer_id ON reviews (reviewer_id);
CREATE INDEX IF NOT EXISTS idx_reviews_reviewed_at ON reviews (reviewed_at);
