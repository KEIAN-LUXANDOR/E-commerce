-- V23: discount coupons, the coupon in each customer's cart, and the coupon used by each order
CREATE TABLE coupons (
    id                  UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    code                VARCHAR(30)   NOT NULL,
    description         VARCHAR(200)  NOT NULL DEFAULT '',
    type                VARCHAR(10)   NOT NULL CHECK (type IN ('PERCENT','FLAT')),
    value               BIGINT        NOT NULL CHECK (value > 0),          -- PERCENT: 1-100. FLAT: cents
    min_order_paise     BIGINT        NOT NULL DEFAULT 0 CHECK (min_order_paise >= 0),
    max_discount_paise  BIGINT        CHECK (max_discount_paise IS NULL OR max_discount_paise > 0),
    starts_at           TIMESTAMPTZ   NOT NULL,
    ends_at             TIMESTAMPTZ,
    usage_limit         INT           CHECK (usage_limit IS NULL OR usage_limit > 0),
    active              BOOLEAN       NOT NULL DEFAULT true,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT coupons_percent_chk CHECK (type <> 'PERCENT' OR value <= 100),
    CONSTRAINT coupons_dates_chk CHECK (ends_at IS NULL OR ends_at > starts_at),
    CONSTRAINT coupons_code_chk CHECK (code ~ '^[A-Z0-9_-]{3,30}$')
);

CREATE UNIQUE INDEX coupons_code_uk ON coupons (code);

-- The coupon a customer has applied to their cart (at most one)
CREATE TABLE cart_coupons (
    user_id     UUID         PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    coupon_id   UUID         NOT NULL REFERENCES coupons(id) ON DELETE CASCADE,
    applied_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- The coupon used by an order. A coupon counts as "used" once the order is paid.
ALTER TABLE orders
    ADD COLUMN coupon_id   UUID REFERENCES coupons(id) ON DELETE SET NULL,
    ADD COLUMN coupon_code VARCHAR(30);

CREATE INDEX orders_coupon_idx ON orders (coupon_id) WHERE coupon_id IS NOT NULL;
