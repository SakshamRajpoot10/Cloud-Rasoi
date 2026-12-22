-- V006: Approved knowledge base documents (pgvector optional extension)
-- Run CREATE EXTENSION IF NOT EXISTS vector; manually with setup role when available on PostgreSQL.
CREATE TABLE IF NOT EXISTS knowledge_docs (
    id BIGSERIAL PRIMARY KEY,
    source_id VARCHAR(120) NOT NULL,
    revision INT NOT NULL DEFAULT 1,
    doc_type VARCHAR(40) NOT NULL,
    title VARCHAR(255) NOT NULL,
    body TEXT NOT NULL,
    locale VARCHAR(16) NOT NULL DEFAULT 'en',
    visibility VARCHAR(20) NOT NULL DEFAULT 'PUBLIC',
    source_url VARCHAR(500),
    content_hash VARCHAR(64) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(source_id, revision)
);
