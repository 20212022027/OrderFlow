CREATE TABLE courier_account_activity (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    courier_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    manager_id UUID REFERENCES users(id) ON DELETE SET NULL,
    action VARCHAR(32) NOT NULL CHECK (action IN (
        'CREATED','EDITED','PASSWORD_RESET','SUSPENDED','UNSUSPENDED',
        'ARCHIVED','RESTORED','PHOTO_UPDATED','PHOTO_REMOVED'
    )),
    details TEXT NOT NULL DEFAULT '',
    reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_courier_activity_history
    ON courier_account_activity(courier_id, created_at DESC, id DESC);
