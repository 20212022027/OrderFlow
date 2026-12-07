CREATE TABLE IF NOT EXISTS transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    wallet_id UUID NOT NULL REFERENCES wallets(id),
    courier_id UUID NOT NULL REFERENCES users(id),

    type VARCHAR(20) NOT NULL
        CHECK (type IN ('EARNING', 'WITHDRAWAL')),

    amount BIGINT NOT NULL CHECK (amount > 0),

    order_id UUID REFERENCES orders(id),

    withdrawal_request_id UUID
        REFERENCES withdrawal_requests(id),

    description TEXT NOT NULL DEFAULT '',

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CHECK (
        (
            type = 'EARNING'
            AND order_id IS NOT NULL
            AND withdrawal_request_id IS NULL
        )
        OR
        (
            type = 'WITHDRAWAL'
            AND withdrawal_request_id IS NOT NULL
            AND order_id IS NULL
        )
    )
);

CREATE INDEX IF NOT EXISTS idx_transactions_wallet
    ON transactions(wallet_id);

CREATE INDEX IF NOT EXISTS idx_transactions_courier
    ON transactions(courier_id);

CREATE INDEX IF NOT EXISTS idx_transactions_created_at
    ON transactions(created_at);

CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_order_earning
    ON transactions(order_id)
    WHERE type = 'EARNING';

CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_withdrawal
    ON transactions(withdrawal_request_id)
    WHERE type = 'WITHDRAWAL';
