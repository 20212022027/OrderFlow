CREATE TABLE IF NOT EXISTS notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    user_id UUID NOT NULL REFERENCES users(id),

    type VARCHAR(50) NOT NULL
        CHECK (type IN (
            'NEW_ORDER',
            'ORDER_ACCEPTED',
            'ORDER_RELEASED',
            'ORDER_DELIVERED',
            'ORDER_CANCELLED',
            'PAYMENT_RECEIVED',
            'EARNING_RECEIVED',
            'WITHDRAWAL_REQUESTED',
            'WITHDRAWAL_SCHEDULED',
            'WITHDRAWAL_RESCHEDULE_REQUESTED',
            'WITHDRAWAL_RESCHEDULED',
            'WITHDRAWAL_AWAITING_CONFIRMATION',
            'WITHDRAWAL_COMPLETED',
            'WITHDRAWAL_REJECTED',
            'WITHDRAWAL_CANCELLED',
            'CASH_SETTLEMENT_CONFIRMED',
            'SYSTEM'
        )),

    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,

    order_id UUID REFERENCES orders(id),

    withdrawal_request_id UUID
        REFERENCES withdrawal_requests(id),

    is_read BOOLEAN NOT NULL DEFAULT FALSE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    read_at TIMESTAMPTZ,

    CHECK (
        (is_read = FALSE AND read_at IS NULL)
        OR
        (is_read = TRUE AND read_at IS NOT NULL)
    )
);

CREATE INDEX IF NOT EXISTS idx_notifications_user
    ON notifications(user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_notifications_unread
    ON notifications(user_id)
    WHERE is_read = FALSE;
