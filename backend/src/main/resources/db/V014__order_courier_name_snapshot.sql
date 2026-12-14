ALTER TABLE orders ADD COLUMN courier_first_name VARCHAR(100),
                   ADD COLUMN courier_last_name VARCHAR(100);
-- Legacy rows: only the names known at migration time are available.
UPDATE orders o SET courier_first_name = u.first_name,
                    courier_last_name = u.last_name
FROM users u WHERE o.courier_id = u.id;
CREATE FUNCTION orderflow_snapshot_courier_name() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        IF NEW.courier_id IS NOT DISTINCT FROM OLD.courier_id THEN
            NEW.courier_first_name := OLD.courier_first_name;
            NEW.courier_last_name := OLD.courier_last_name;
            RETURN NEW;
        END IF;
    END IF;
    IF NEW.courier_id IS NULL THEN
        NEW.courier_first_name := NULL;
        NEW.courier_last_name := NULL;
    ELSE
        SELECT first_name, last_name INTO STRICT NEW.courier_first_name, NEW.courier_last_name
        FROM users WHERE id = NEW.courier_id;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER orderflow_courier_snapshot
BEFORE INSERT OR UPDATE OF courier_id, courier_first_name, courier_last_name ON orders
FOR EACH ROW EXECUTE FUNCTION orderflow_snapshot_courier_name();
ALTER TABLE orders ADD CONSTRAINT orders_courier_snapshot_check CHECK (
    (courier_id IS NULL AND courier_first_name IS NULL AND courier_last_name IS NULL)
    OR (courier_id IS NOT NULL AND courier_first_name IS NOT NULL AND courier_last_name IS NOT NULL)
);
