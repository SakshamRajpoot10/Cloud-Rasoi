-- V007: Assistant proposals & feedback (no raw audio persisted)
CREATE TABLE IF NOT EXISTS assistant_proposals (
    proposal_id VARCHAR(64) PRIMARY KEY,
    thread_id VARCHAR(64) NOT NULL,
    user_id BIGINT,
    action_type VARCHAR(40) NOT NULL,
    payload_json VARCHAR(4000) NOT NULL,
    cart_version INT NOT NULL DEFAULT 0,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS assistant_feedback (
    id BIGSERIAL PRIMARY KEY,
    thread_id VARCHAR(64) NOT NULL,
    message_id VARCHAR(64),
    rating VARCHAR(20) NOT NULL,
    comment VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
