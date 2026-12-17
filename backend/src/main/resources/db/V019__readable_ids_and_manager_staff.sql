-- Stable presentation identifiers; UUID keys and relationships remain unchanged.
CREATE FUNCTION orderflow_label(prefix text, number bigint, width integer) RETURNS text
LANGUAGE sql IMMUTABLE STRICT AS $$ SELECT prefix || '-' || lpad(number::text, greatest(width,length(number::text)), '0') $$;
ALTER TABLE users ADD COLUMN business_owner_id uuid REFERENCES users(id) ON DELETE RESTRICT;
ALTER TABLE users ADD CONSTRAINT staff_manager_only CHECK (business_owner_id IS NULL OR (role='MANAGER' AND business_owner_id<>id));
CREATE INDEX users_business_owner_idx ON users(business_owner_id);
ALTER TABLE users DROP CONSTRAINT users_archive_state_check;
ALTER TABLE users ADD CONSTRAINT users_archive_state_check CHECK (archived_at IS NULL OR (NOT is_active AND (role='COURIER' OR business_owner_id IS NOT NULL)));
-- Existing standalone manager accounts retain their scope. A staff manager shares the root manager's orders/customers.
CREATE FUNCTION orderflow_scope(actor uuid) RETURNS uuid LANGUAGE sql STABLE STRICT AS $$
    SELECT coalesce((SELECT business_owner_id FROM users WHERE id=actor),actor)
$$;
CREATE SEQUENCE orderflow_public_mgr_seq;
CREATE SEQUENCE orderflow_public_cur_seq;
CREATE SEQUENCE orderflow_public_fin_seq;
ALTER TABLE users ADD COLUMN display_id text;
CREATE FUNCTION orderflow_user_label() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
    IF NEW.display_id IS NULL THEN
        IF NEW.role='MANAGER' THEN NEW.display_id=orderflow_label('MGR',nextval('orderflow_public_mgr_seq'),4);
        ELSE NEW.display_id=orderflow_label('CUR',nextval('orderflow_public_cur_seq'),4); END IF;
    END IF; RETURN NEW;
END; $$;
CREATE TRIGGER users_display_insert BEFORE INSERT ON users FOR EACH ROW EXECUTE FUNCTION orderflow_user_label();
DO $$ DECLARE r record; BEGIN
    FOR r IN SELECT id,role FROM users ORDER BY created_at,id LOOP
        IF r.role='MANAGER' THEN UPDATE users SET display_id=orderflow_label('MGR',nextval('orderflow_public_mgr_seq'),4) WHERE id=r.id;
        ELSE UPDATE users SET display_id=orderflow_label('CUR',nextval('orderflow_public_cur_seq'),4) WHERE id=r.id; END IF;
    END LOOP;
END; $$;
ALTER TABLE users ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
CREATE SEQUENCE orderflow_public_prd_seq;
ALTER TABLE products ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM products ORDER BY id LOOP
    UPDATE products SET display_id=orderflow_label('PRD',nextval('orderflow_public_prd_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE products ALTER COLUMN display_id SET DEFAULT orderflow_label('PRD',nextval('orderflow_public_prd_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
CREATE SEQUENCE orderflow_public_cus_seq;
ALTER TABLE customers ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM customers ORDER BY id LOOP
    UPDATE customers SET display_id=orderflow_label('CUS',nextval('orderflow_public_cus_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE customers ALTER COLUMN display_id SET DEFAULT orderflow_label('CUS',nextval('orderflow_public_cus_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
CREATE SEQUENCE orderflow_public_pay_seq;
ALTER TABLE payments ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM payments ORDER BY id LOOP
    UPDATE payments SET display_id=orderflow_label('PAY',nextval('orderflow_public_pay_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE payments ALTER COLUMN display_id SET DEFAULT orderflow_label('PAY',nextval('orderflow_public_pay_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
CREATE SEQUENCE orderflow_public_wal_seq;
ALTER TABLE wallets ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM wallets ORDER BY id LOOP
    UPDATE wallets SET display_id=orderflow_label('WAL',nextval('orderflow_public_wal_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE wallets ALTER COLUMN display_id SET DEFAULT orderflow_label('WAL',nextval('orderflow_public_wal_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
CREATE SEQUENCE orderflow_public_wdr_seq;
ALTER TABLE withdrawal_requests ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM withdrawal_requests ORDER BY id LOOP
    UPDATE withdrawal_requests SET display_id=orderflow_label('WDR',nextval('orderflow_public_wdr_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE withdrawal_requests ALTER COLUMN display_id SET DEFAULT orderflow_label('WDR',nextval('orderflow_public_wdr_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
CREATE SEQUENCE orderflow_public_trx_seq;
ALTER TABLE transactions ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM transactions ORDER BY id LOOP
    UPDATE transactions SET display_id=orderflow_label('TRX',nextval('orderflow_public_trx_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE transactions ALTER COLUMN display_id SET DEFAULT orderflow_label('TRX',nextval('orderflow_public_trx_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
CREATE SEQUENCE orderflow_public_ntf_seq;
ALTER TABLE notifications ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM notifications ORDER BY id LOOP
    UPDATE notifications SET display_id=orderflow_label('NTF',nextval('orderflow_public_ntf_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE notifications ALTER COLUMN display_id SET DEFAULT orderflow_label('NTF',nextval('orderflow_public_ntf_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
CREATE SEQUENCE orderflow_public_act_seq;
ALTER TABLE courier_account_activity ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM courier_account_activity ORDER BY id LOOP
    UPDATE courier_account_activity SET display_id=orderflow_label('ACT',nextval('orderflow_public_act_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE courier_account_activity ALTER COLUMN display_id SET DEFAULT orderflow_label('ACT',nextval('orderflow_public_act_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
CREATE SEQUENCE orderflow_public_itm_seq;
ALTER TABLE order_items ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM order_items ORDER BY id LOOP
    UPDATE order_items SET display_id=orderflow_label('ITM',nextval('orderflow_public_itm_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE order_items ALTER COLUMN display_id SET DEFAULT orderflow_label('ITM',nextval('orderflow_public_itm_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
CREATE SEQUENCE orderflow_public_csh_seq;
ALTER TABLE cash_settlements ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM cash_settlements ORDER BY id LOOP
    UPDATE cash_settlements SET display_id=orderflow_label('CSH',nextval('orderflow_public_csh_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE cash_settlements ALTER COLUMN display_id SET DEFAULT orderflow_label('CSH',nextval('orderflow_public_csh_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
ALTER TABLE withdrawal_history ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM withdrawal_history ORDER BY id LOOP
    UPDATE withdrawal_history SET display_id=orderflow_label('FIN',nextval('orderflow_public_fin_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE withdrawal_history ALTER COLUMN display_id SET DEFAULT orderflow_label('FIN',nextval('orderflow_public_fin_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
ALTER TABLE order_payment_issue_events ADD COLUMN display_id text;
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM order_payment_issue_events ORDER BY id LOOP
    UPDATE order_payment_issue_events SET display_id=orderflow_label('FIN',nextval('orderflow_public_fin_seq'),4) WHERE id=r.id;
END LOOP; END; $$;
ALTER TABLE order_payment_issue_events ALTER COLUMN display_id SET DEFAULT orderflow_label('FIN',nextval('orderflow_public_fin_seq'),4), ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
ALTER TABLE payments ADD COLUMN audit_display_id text DEFAULT orderflow_label('FIN',nextval('orderflow_public_fin_seq'),4) NOT NULL UNIQUE;
ALTER TABLE transactions ADD COLUMN audit_display_id text DEFAULT orderflow_label('FIN',nextval('orderflow_public_fin_seq'),4) NOT NULL UNIQUE;
ALTER TABLE orders ADD COLUMN display_id text;
-- Preserve old order_number values and keep the same number for all new orders.
UPDATE orders SET display_id=order_number WHERE order_number ~ '^ORD-[0-9]{6,}$';
SELECT setval('orderflow_order_number_seq',greatest((SELECT last_value FROM orderflow_order_number_seq),coalesce((SELECT max(substring(display_id FROM 5)::bigint) FROM orders WHERE display_id ~ '^ORD-[0-9]{6,17}$'),0)+1),true);
DO $$ DECLARE r record; BEGIN FOR r IN SELECT id FROM orders WHERE display_id IS NULL ORDER BY created_at,id LOOP
    UPDATE orders SET display_id=orderflow_label('ORD',nextval('orderflow_order_number_seq'),6) WHERE id=r.id;
END LOOP; END; $$;
-- Do not consume ORD-000001 on an empty freshly reset database.
SELECT setval('orderflow_order_number_seq',1,false) WHERE NOT EXISTS(SELECT 1 FROM orders);
ALTER TABLE orders ALTER COLUMN display_id SET NOT NULL, ADD UNIQUE(display_id);
CREATE FUNCTION orderflow_order_label() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
    IF NEW.display_id IS NULL THEN
        IF NEW.order_number ~ '^ORD-[0-9]{6,}$' THEN NEW.display_id=NEW.order_number;
        ELSE NEW.display_id=orderflow_label('ORD',nextval('orderflow_order_number_seq'),6); END IF;
    END IF; RETURN NEW;
END; $$;
CREATE TRIGGER orders_display_insert BEFORE INSERT ON orders FOR EACH ROW EXECUTE FUNCTION orderflow_order_label();
-- The old services already broadcast unassigned withdrawal events to every active manager.
-- Mirror only owner-directed events, not these existing broadcasts.
CREATE FUNCTION orderflow_mirror_owner_notification() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
    IF NEW.type='WITHDRAWAL_REQUESTED' OR (NEW.type='WITHDRAWAL_CANCELLED' AND EXISTS(SELECT 1 FROM withdrawal_requests WHERE id=NEW.withdrawal_request_id AND manager_id IS NULL)) THEN RETURN NEW; END IF;
    INSERT INTO notifications(user_id,type,title,message,order_id,withdrawal_request_id,is_read,created_at)
    SELECT id,NEW.type,NEW.title,NEW.message,NEW.order_id,NEW.withdrawal_request_id,FALSE,NEW.created_at
    FROM users WHERE business_owner_id=NEW.user_id AND role='MANAGER' AND is_active AND NOT must_change_password;
    RETURN NEW;
END; $$;
CREATE TRIGGER notifications_staff_mirror AFTER INSERT ON notifications FOR EACH ROW EXECUTE FUNCTION orderflow_mirror_owner_notification();
