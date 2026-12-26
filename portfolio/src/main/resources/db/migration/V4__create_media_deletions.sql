-- Track physical blob deletion after media metadata is removed.
-- Do not reference media_assets: that row must already be deleted.
CREATE TABLE media_deletions (
    id BIGINT PRIMARY KEY,
    object_key VARCHAR(1024) NOT NULL UNIQUE,
    queued_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
