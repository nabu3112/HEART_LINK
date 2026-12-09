-- R2: per-user low watermark for recommendations.
-- Invariant: every user id <= scan_from_id (other than the user itself) has already been swiped by user_id,
-- so the recommendation query can start scanning after it instead of from id 1.
CREATE TABLE feed_state (
    user_id      BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    scan_from_id BIGINT NOT NULL DEFAULT 0
);
