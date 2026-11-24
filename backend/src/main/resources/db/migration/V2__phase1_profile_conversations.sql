-- Phase 1: educator profile, token revocation, conversations and pending actions.

ALTER TABLE teachers ADD COLUMN IF NOT EXISTS timezone VARCHAR(64);
ALTER TABLE teachers ADD COLUMN IF NOT EXISTS locale VARCHAR(32);
ALTER TABLE teachers ADD COLUMN IF NOT EXISTS token_version INTEGER NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS conversations (
    id BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT NOT NULL REFERENCES teachers (id),
    title VARCHAR(255),
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);
CREATE INDEX IF NOT EXISTS ix_conversations_teacher_updated ON conversations (teacher_id, updated_at);

CREATE TABLE IF NOT EXISTS conversation_messages (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES conversations (id),
    role VARCHAR(32) NOT NULL,
    content TEXT NOT NULL,
    metadata_json TEXT,
    client_message_id VARCHAR(128),
    created_at TIMESTAMP(6)
);
CREATE INDEX IF NOT EXISTS ix_conversation_messages_conversation ON conversation_messages (conversation_id, id);
CREATE UNIQUE INDEX IF NOT EXISTS ux_conversation_messages_client
    ON conversation_messages (conversation_id, client_message_id);

CREATE TABLE IF NOT EXISTS pending_actions (
    id BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT NOT NULL REFERENCES teachers (id),
    conversation_id BIGINT NOT NULL REFERENCES conversations (id),
    action_type VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    summary VARCHAR(1000),
    payload_json TEXT NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS ix_pending_actions_conversation_status
    ON pending_actions (conversation_id, status);
CREATE INDEX IF NOT EXISTS ix_pending_actions_teacher ON pending_actions (teacher_id);
