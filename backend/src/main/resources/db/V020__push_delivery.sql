-- Push transport only. Existing notification history is authoritative.
CREATE TABLE push_devices (
    token text PRIMARY KEY CHECK (length(token) BETWEEN 16 AND 4096),
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    auth_version bigint NOT NULL,
    binding text NOT NULL CHECK (binding ~ '^[0-9a-f]{64}$'),
    expires_at timestamptz NOT NULL,
    registered_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX push_devices_user_idx ON push_devices(user_id);
CREATE TABLE push_deliveries (
    token text NOT NULL REFERENCES push_devices(token) ON DELETE CASCADE,
    notification_id uuid NOT NULL REFERENCES notifications(id) ON DELETE CASCADE,
    binding text NOT NULL,
    attempts integer NOT NULL CHECK (attempts BETWEEN 1 AND 5),
    next_attempt_at timestamptz NOT NULL,
    accepted boolean NOT NULL DEFAULT false,
    PRIMARY KEY (token, notification_id, binding)
);
