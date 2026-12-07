CREATE TABLE IF NOT EXISTS withdrawal_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    courier_id UUID NOT NULL REFERENCES users(id),
    wallet_id UUID NOT NULL REFERENCES wallets(id),

    amount BIGINT NOT NULL CHECK (amount > 0),

    method VARCHAR(20) NOT NULL
        CHECK (method IN ('CASH', 'BANK_TRANSFER')),

    status VARCHAR(30) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN (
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

    transfer_details TEXT,

    scheduled_at TIMESTAMPTZ,
    meeting_location TEXT,

    manager_id UUID REFERENCES users(id),
    manager_note TEXT NOT NULL DEFAULT '',

    reschedule_reason TEXT,
    rejection_reason TEXT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    manager_confirmed_at TIMESTAMPTZ,
    courier_confirmed_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,

    CHECK (
        method <> 'BANK_TRANSFER'
        OR NULLIF(TRIM(transfer_details), '') IS NOT NULL
    ),

    CHECK (
        status NOT IN ('SCHEDULED', 'RESCHEDULED')
        OR (method = 'CASH' AND scheduled_at IS NOT NULL)
    ),

    CHECK (
        status <> 'COMPLETED'
        OR (
            manager_confirmed_at IS NOT NULL
            AND courier_confirmed_at IS NOT NULL
            AND completed_at IS NOT NULL
        )
    )
);

CREATE INDEX IF NOT EXISTS idx_withdrawals_courier
    ON withdrawal_requests(courier_id);

CREATE INDEX IF NOT EXISTS idx_withdrawals_wallet
    ON withdrawal_requests(wallet_id);

CREATE INDEX IF NOT EXISTS idx_withdrawals_status
    ON withdrawal_requests(status);
