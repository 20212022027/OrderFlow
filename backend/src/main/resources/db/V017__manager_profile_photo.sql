CREATE TABLE manager_profile_photos (
    manager_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    image_bytes BYTEA NOT NULL CHECK (octet_length(image_bytes) BETWEEN 1 AND 2097152),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
