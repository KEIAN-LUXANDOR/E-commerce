-- V22: customer returns and their history
CREATE SEQUENCE return_number_seq START WITH 100001;

CREATE TABLE returns (
    id             UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    return_number  VARCHAR(20)   NOT NULL UNIQUE,        -- e.g. RT100001
    order_id       UUID          NOT NULL REFERENCES orders(id),
    user_id        UUID          NOT NULL REFERENCES users(id),
    status         VARCHAR(20)   NOT NULL CHECK (status IN ('REQUESTED','APPROVED','RECEIVED','REFUNDED','REJECTED')),
    reason         VARCHAR(100)  NOT NULL,
    details        VARCHAR(2000) NOT NULL,
    refund_paise   BIGINT        CHECK (refund_paise IS NULL OR refund_paise > 0),
    requested_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- One open (not rejected) return per order
CREATE UNIQUE INDEX returns_one_open_per_order ON returns (order_id) WHERE status <> 'REJECTED';
CREATE INDEX returns_status_idx ON returns (status, requested_at DESC);

CREATE TABLE return_events (
    id          UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    return_id   UUID          NOT NULL REFERENCES returns(id) ON DELETE CASCADE,
    status      VARCHAR(20)   NOT NULL CHECK (status IN ('REQUESTED','APPROVED','RECEIVED','REFUNDED','REJECTED')),
    actor_name  VARCHAR(100),
    note        VARCHAR(500),
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX return_events_return_idx ON return_events (return_id, created_at);

ALTER TABLE refunds ADD CONSTRAINT refunds_return_fk FOREIGN KEY (return_id) REFERENCES returns(id);
