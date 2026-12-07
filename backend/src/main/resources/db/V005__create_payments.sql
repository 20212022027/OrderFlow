CREATE TABLE IF NOT EXISTS payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    order_id UUID NOT NULL REFERENCES orders(id),

    amount BIGINT NOT NULL
        CHECK (amount > 0),

    method VARCHAR(20) NOT NULL
        CHECK (method IN ('CASH', 'CARD')),

    received_by_user_id UUID NOT NULL REFERENCES users(id),

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_payments_order
    ON payments(order_id);

CREATE INDEX IF NOT EXISTS idx_payments_received_by
    ON payments(received_by_user_id);

CREATE INDEX IF NOT EXISTS idx_payments_created_at
    ON payments(created_at);
