-- R5: stored results of swipes, keyed by (user, client-chosen key). Rows older than the TTL are purged.
CREATE TABLE idempotency_keys (
    user_id       BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    idem_key      VARCHAR(64)  NOT NULL,
    request_hash  VARCHAR(64)  NOT NULL,
    status_code   INTEGER      NOT NULL,
    response_body TEXT         NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (user_id, idem_key)
);
CREATE INDEX idx_idempotency_keys_created_at ON idempotency_keys (created_at);
