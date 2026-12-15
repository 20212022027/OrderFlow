-- The previous experimental V018 exists only in the separately archived offline test database.
CREATE TABLE customers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    manager_id UUID NOT NULL REFERENCES users(id),
    full_name VARCHAR(200) NOT NULL CHECK (length(trim(full_name)) > 0),
    phone VARCHAR(30) NOT NULL CHECK (length(trim(phone)) > 0),
    address TEXT NOT NULL CHECK (length(trim(address)) BETWEEN 1 AND 1000),
    notes TEXT NOT NULL DEFAULT '' CHECK (length(notes) <= 5000),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (manager_id,id)
);
CREATE UNIQUE INDEX customers_unique_identity ON customers(manager_id,lower(full_name),phone);
ALTER TABLE orders ADD COLUMN customer_id UUID;
ALTER TABLE orders ADD CONSTRAINT orders_customer_owner_fk FOREIGN KEY (manager_id,customer_id) REFERENCES customers(manager_id,id);
CREATE INDEX orders_customer_idx ON orders(customer_id);
-- Separate aggregates avoid multiplying payment amounts by the number of order items.
CREATE VIEW manager_order_financials AS
SELECT o.id,o.manager_id,o.customer_id,o.courier_id,o.status,o.created_at,o.order_number,
       o.courier_reward,o.approved_shortfall,
       COALESCE(i.total,0)::bigint AS total_amount,
       COALESCE(p.paid,0)::bigint AS paid_amount,
       COALESCE(p.cash,0)::bigint AS cash_paid,
       COALESCE(p.card,0)::bigint AS card_paid,
       GREATEST(COALESCE(i.total,0)-COALESCE(p.paid,0)-o.approved_shortfall,0)::bigint AS outstanding,
       GREATEST(COALESCE(p.paid,0)-COALESCE(i.total,0),0)::bigint AS overpaid
FROM orders o
LEFT JOIN (SELECT order_id,SUM(quantity::numeric*unit_price) AS total FROM order_items GROUP BY order_id) i ON i.order_id=o.id
LEFT JOIN (SELECT order_id,SUM(amount) AS paid,SUM(amount) FILTER (WHERE method='CASH') AS cash,SUM(amount) FILTER (WHERE method='CARD') AS card FROM payments GROUP BY order_id) p ON p.order_id=o.id;
