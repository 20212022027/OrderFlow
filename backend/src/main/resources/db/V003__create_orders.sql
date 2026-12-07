CREATE TABLE IF NOT EXISTS orders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    order_number VARCHAR(50) UNIQUE NOT NULL,

    customer_name VARCHAR(200) NOT NULL,
    customer_phone VARCHAR(30) NOT NULL,
    delivery_address TEXT NOT NULL,

    courier_reward BIGINT NOT NULL
        CHECK (courier_reward >= 0),

    manager_id UUID NOT NULL REFERENCES users(id),
    courier_id UUID REFERENCES users(id),

    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE'
        CHECK (status IN (
            'AVAILABLE',
            'ACCEPTED',
            'ON_THE_WAY',
            'DELIVERED',
            'CANCELLED'
        )),

    notes TEXT NOT NULL DEFAULT '',

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    scheduled_delivery_at TIMESTAMPTZ,
    accepted_at TIMESTAMPTZ,
    delivered_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_orders_status
    ON orders(status);

CREATE INDEX IF NOT EXISTS idx_orders_courier
    ON orders(courier_id);

CREATE INDEX IF NOT EXISTS idx_orders_manager
    ON orders(manager_id);
