CREATE TABLE IF NOT EXISTS withdrawal_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    withdrawal_request_id UUID NOT NULL
        REFERENCES withdrawal_requests(id),

    changed_by_user_id UUID NOT NULL
        REFERENCES users(id),

    old_status VARCHAR(30),

    new_status VARCHAR(30) NOT NULL
        CHECK (new_status IN (
            'PENDING',
            'SCHEDULED',
            'RESCHEDULE_REQUESTED',
            'RESCHEDULED',
            'PROCESSING',
            'AWAITING_CONFIRMATION',
            'COMPLETED',
            'REJECTED',
            'CANCELLED'
        )),

    old_scheduled_at TIMESTAMPTZ,
    new_scheduled_at TIMESTAMPTZ,

    old_meeting_location TEXT,
    new_meeting_location TEXT,

    reason TEXT NOT NULL DEFAULT '',

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_withdrawal_history_request
    ON withdrawal_history(withdrawal_request_id, created_at);

CREATE INDEX IF NOT EXISTS idx_withdrawal_history_user
    ON withdrawal_history(changed_by_user_id);
