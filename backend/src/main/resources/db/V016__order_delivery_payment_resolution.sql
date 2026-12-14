ALTER TABLE orders ADD COLUMN delivery_method VARCHAR(20) NOT NULL DEFAULT 'COURIER_DELIVERY',
    ADD COLUMN payment_issue_status VARCHAR(20),
    ADD COLUMN payment_issue_reason TEXT,
    ADD COLUMN payment_decision_reason TEXT,
    ADD COLUMN approved_shortfall BIGINT NOT NULL DEFAULT 0;
ALTER TABLE orders ADD CONSTRAINT orders_delivery_method_check CHECK (
    delivery_method IN ('COURIER_DELIVERY','SELF_PICKUP') AND
    (delivery_method <> 'SELF_PICKUP' OR (courier_id IS NULL AND courier_reward = 0)));
ALTER TABLE orders ADD CONSTRAINT orders_payment_resolution_check CHECK (
    approved_shortfall >= 0 AND
    (payment_issue_status IS NULL OR payment_issue_status IN ('OPEN','ACCEPTED','REQUIRE_FULL','REJECTED','RESOLVED')) AND
    (approved_shortfall = 0 OR payment_issue_status IS NOT DISTINCT FROM 'ACCEPTED'));
CREATE SEQUENCE orderflow_order_number_seq;
-- Old application generated UUID-based numbers; tolerate manually inserted numeric numbers too.
SELECT setval('orderflow_order_number_seq', GREATEST(1, COALESCE((SELECT MAX(substring(order_number FROM 5)::bigint) FROM orders WHERE order_number ~ '^ORD-[0-9]{1,17}$'), 0) + 1), false);
CREATE TABLE order_payment_issue_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    actor_id UUID NOT NULL REFERENCES users(id),
    action VARCHAR(20) NOT NULL CHECK (action IN ('OPEN','ACCEPTED','REQUIRE_FULL','REJECTED','RESOLVED')),
    reason TEXT NOT NULL,
    paid_amount BIGINT NOT NULL CHECK (paid_amount >= 0),
    outstanding_amount BIGINT NOT NULL CHECK (outstanding_amount >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_order_payment_issue_events_order ON order_payment_issue_events(order_id, created_at);
