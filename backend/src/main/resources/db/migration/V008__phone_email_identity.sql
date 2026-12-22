-- V008: Additive Phone.Email OTP verification tables (does not alter legacy users rows)
CREATE TABLE IF NOT EXISTS phone_email_attempts (
    attempt_id VARCHAR(64) PRIMARY KEY,
    browser_hash VARCHAR(128) NOT NULL,
    state_hash VARCHAR(128) NOT NULL,
    destination VARCHAR(32) NOT NULL DEFAULT 'LOGIN',
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    token_digest VARCHAR(128) UNIQUE,
    user_id BIGINT,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_pe_attempts_status_exp ON phone_email_attempts(status, expires_at);

CREATE TABLE IF NOT EXISTS verified_phone_identities (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    phone_e164 VARCHAR(16) NOT NULL UNIQUE,
    provider VARCHAR(32) NOT NULL DEFAULT 'PHONE_EMAIL',
    verified_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_verified_phone_user ON verified_phone_identities(user_id);
