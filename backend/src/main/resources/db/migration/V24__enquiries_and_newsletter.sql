-- V24: viewing requests and diamond questions; newsletter subscribers (double opt-in)
CREATE TABLE enquiries (
    id              UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID          REFERENCES users(id) ON DELETE SET NULL,
    type            VARCHAR(20)   NOT NULL CHECK (type IN ('CONTACT','VIEWING','DIAMOND_QUESTION')),
    status          VARCHAR(20)   NOT NULL DEFAULT 'NEW' CHECK (status IN ('NEW','IN_PROGRESS','DONE')),
    full_name       VARCHAR(100)  NOT NULL,
    email           VARCHAR(255)  NOT NULL,
    phone           VARCHAR(25)   NOT NULL,
    message         VARCHAR(5000) NOT NULL,
    product_slug    VARCHAR(200),
    preferred_date  DATE,
    preferred_time  VARCHAR(10)   CHECK (preferred_time IN ('MORNING','AFTERNOON','EVENING')),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX enquiries_status_created_idx ON enquiries (status, created_at DESC);

CREATE TABLE newsletter_subscribers (
    id                  UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    email               VARCHAR(255)  NOT NULL,
    status              VARCHAR(20)   NOT NULL CHECK (status IN ('PENDING','CONFIRMED','UNSUBSCRIBED')),
    confirm_token_hash  VARCHAR(64),                    -- SHA-256 of the link sent by email
    unsubscribe_token   VARCHAR(64)   NOT NULL,         -- in every newsletter email
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    confirmed_at        TIMESTAMPTZ,
    unsubscribed_at     TIMESTAMPTZ
);

CREATE UNIQUE INDEX newsletter_email_uk ON newsletter_subscribers (LOWER(email));
CREATE UNIQUE INDEX newsletter_unsubscribe_token_uk ON newsletter_subscribers (unsubscribe_token);
CREATE INDEX newsletter_confirm_token_idx ON newsletter_subscribers (confirm_token_hash) WHERE confirm_token_hash IS NOT NULL;
