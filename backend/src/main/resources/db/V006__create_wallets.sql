CREATE TABLE IF NOT EXISTS wallets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    courier_id UUID UNIQUE NOT NULL REFERENCES users(id),

    total_earnings BIGINT NOT NULL DEFAULT 0
        CHECK (total_earnings >= 0),

    total_withdrawn BIGINT NOT NULL DEFAULT 0
        CHECK (total_withdrawn >= 0),

    reserved_balance BIGINT NOT NULL DEFAULT 0
        CHECK (reserved_balance >= 0),

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CHECK (total_withdrawn <= total_earnings),

    CHECK (
        reserved_balance <= total_earnings - total_withdrawn
    )
);
