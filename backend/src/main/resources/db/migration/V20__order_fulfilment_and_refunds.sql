-- V20: shipping and delivery of orders, order history, internal notes, refunds.

-- ---------- Shipping fields on each order ----------
ALTER TABLE orders
    ADD COLUMN shipped_at       TIMESTAMPTZ,
    ADD COLUMN delivered_at     TIMESTAMPTZ,
    ADD COLUMN refunded_at      TIMESTAMPTZ,
    ADD COLUMN courier          VARCHAR(60),
    ADD COLUMN tracking_number  VARCHAR(60),
    ADD COLUMN tracking_url     VARCHAR(500);

-- An admin's cancel reason is free text, longer than the old reason codes
ALTER TABLE orders ALTER COLUMN cancel_reason TYPE VARCHAR(500);

ALTER TABLE orders ADD CONSTRAINT orders_shipment_chk
    CHECK (status NOT IN ('SHIPPED', 'DELIVERED') OR (shipped_at IS NOT NULL AND courier IS NOT NULL
                                                     AND tracking_number IS NOT NULL));

CREATE INDEX orders_status_paid_idx ON orders (status, paid_at);

-- ---------- Every status change of an order: who, when, why ----------
CREATE TABLE order_events (
    id          UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id    UUID          NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    status      VARCHAR(20)   NOT NULL CHECK (status IN ('PENDING_PAYMENT','PAID','SHIPPED','DELIVERED','CANCELLED','REFUNDED')),
    actor_id    UUID          REFERENCES users(id) ON DELETE SET NULL,
    actor_name  VARCHAR(100),                      -- "Customer", "Razorpay", "System" or the admin's name
    note        VARCHAR(500),
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX order_events_order_idx ON order_events (order_id, created_at);

-- ---------- Internal notes (never shown to the customer) ----------
CREATE TABLE order_notes (
    id           UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id     UUID          NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    author_id    UUID          REFERENCES users(id) ON DELETE SET NULL,
    author_name  VARCHAR(100)  NOT NULL,
    text         VARCHAR(2000) NOT NULL,
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX order_notes_order_idx ON order_notes (order_id, created_at);

-- ---------- Payments: failed attempts and refunded payments ----------
ALTER TABLE payments DROP CONSTRAINT payments_status_check;
ALTER TABLE payments ADD CONSTRAINT payments_status_check
    CHECK (status IN ('CREATED','PAID','REFUND_REQUIRED','REFUNDED','FAILED'));
ALTER TABLE payments ADD COLUMN failure_reason VARCHAR(300);

-- ---------- Refunds sent to Razorpay ----------
-- REQUESTED: saved, not yet accepted by Razorpay (sent right after saving, retried every few minutes)
-- PENDING:   accepted by Razorpay, money on its way
-- PROCESSED: Razorpay confirmed the money was returned
-- FAILED:    Razorpay refused it; an admin must look at it
CREATE TABLE refunds (
    id                  UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id          UUID          NOT NULL REFERENCES payments(id),
    order_id            UUID          NOT NULL REFERENCES orders(id),
    return_id           UUID,                                  -- set when the refund is for a return (V22)
    provider_refund_id  VARCHAR(50)   UNIQUE,                  -- e.g. rfnd_Pa1b2C3d4E5f6G
    amount_paise        BIGINT        NOT NULL CHECK (amount_paise > 0),
    currency            VARCHAR(3)    NOT NULL,
    status              VARCHAR(20)   NOT NULL CHECK (status IN ('REQUESTED','PENDING','PROCESSED','FAILED')),
    reason              VARCHAR(30)   NOT NULL CHECK (reason IN ('ORDER_CANCELLED','RETURN','DUPLICATE_PAYMENT','LATE_PAYMENT')),
    attempts            INT           NOT NULL DEFAULT 0,
    last_error          VARCHAR(500),
    requested_by        VARCHAR(100)  NOT NULL,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX refunds_order_idx ON refunds (order_id);
CREATE INDEX refunds_payment_idx ON refunds (payment_id);
CREATE INDEX refunds_open_idx ON refunds (status) WHERE status IN ('REQUESTED','PENDING');

-- Existing payments that were waiting for a manual refund are queued for the automatic one
INSERT INTO refunds (payment_id, order_id, amount_paise, currency, status, reason, requested_by)
SELECT p.id, p.order_id, p.amount_paise, p.currency, 'REQUESTED', 'LATE_PAYMENT', 'System'
FROM payments p
WHERE p.status = 'REFUND_REQUIRED' AND p.provider_payment_id IS NOT NULL;
