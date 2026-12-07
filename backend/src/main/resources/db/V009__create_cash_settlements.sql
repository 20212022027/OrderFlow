CREATE TABLE IF NOT EXISTS cash_settlements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    payment_id UUID UNIQUE NOT NULL
        REFERENCES payments(id),

    courier_id UUID NOT NULL REFERENCES users(id),

    manager_id UUID REFERENCES users(id),

    status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN (
            'PENDING',
            'CONFIRMED'
        )),

    notes TEXT NOT NULL DEFAULT '',

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    confirmed_at TIMESTAMPTZ,

    CHECK (
        (
            status = 'PENDING'
            AND confirmed_at IS NULL
        )
        OR
        (
            status = 'CONFIRMED'
            AND manager_id IS NOT NULL
            AND confirmed_at IS NOT NULL
        )
    )
);

CREATE INDEX IF NOT EXISTS idx_cash_settlements_courier
    ON cash_settlements(courier_id);

CREATE INDEX IF NOT EXISTS idx_cash_settlements_manager
    ON cash_settlements(manager_id);

CREATE INDEX IF NOT EXISTS idx_cash_settlements_status
    ON cash_settlements(status);
