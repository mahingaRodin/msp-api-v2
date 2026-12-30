-- Nullable for pre-reconciliation records. No inferred counts or payouts.
ALTER TABLE shift_reports
    ADD COLUMN opening_float bigint CHECK (opening_float >= 0),
    ADD COLUMN expected_cash bigint,
    ADD COLUMN counted_cash bigint CHECK (counted_cash >= 0),
    ADD COLUMN variance bigint GENERATED ALWAYS AS (counted_cash - expected_cash) STORED,
    ADD COLUMN close_note varchar(500),
    ADD COLUMN reviewed_by uuid REFERENCES users(id),
    ADD COLUMN reviewed_at timestamptz,
    ADD CONSTRAINT discrepancy_note CHECK (counted_cash = expected_cash OR nullif(trim(close_note),'') IS NOT NULL),
    ADD CONSTRAINT independent_reviewer CHECK (reviewed_by <> cashier_id);

CREATE UNIQUE INDEX one_active_register ON shift_reports(cashier_id)
    WHERE shift_end IS NULL AND opening_float IS NOT NULL;

-- Append only. A return decision has no cash effect until a payout is confirmed.
CREATE TABLE register_entries (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shift_id uuid NOT NULL REFERENCES shift_reports(id),
    order_id uuid NOT NULL REFERENCES orders(id),
    refund_id uuid UNIQUE REFERENCES refunds(id),
    request_id uuid UNIQUE,
    tender varchar(12) NOT NULL CHECK (tender IN ('CASH','CARD','UPI')),
    amount bigint NOT NULL CHECK (amount >= 0),
    recorded_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    UNIQUE(order_id, tender, shift_id, refund_id),
    CHECK ((refund_id IS NULL) = (request_id IS NOT NULL))
);
CREATE UNIQUE INDEX register_sale ON register_entries(order_id) WHERE refund_id IS NULL;
CREATE UNIQUE INDEX register_payout ON register_entries(order_id) WHERE refund_id IS NOT NULL;
CREATE INDEX register_shift ON register_entries(shift_id);
