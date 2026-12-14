-- V20: seller accounts. A seller logs in with the users table (role SELLER);
-- the business details and the admin's approval decision live here.
ALTER TABLE users DROP CONSTRAINT users_role_chk;
ALTER TABLE users ADD CONSTRAINT users_role_chk CHECK (role IN ('CUSTOMER', 'ADMIN', 'SELLER'));

CREATE TABLE seller_profiles (
    user_id        UUID          PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    business_name  VARCHAR(150)  NOT NULL,
    contact_phone  VARCHAR(25)   NOT NULL,
    country        VARCHAR(2)    NOT NULL,
    city           VARCHAR(100),
    gst_number     VARCHAR(15),
    website        VARCHAR(255),
    about          VARCHAR(2000),
    status         VARCHAR(20)   NOT NULL DEFAULT 'PENDING'
                   CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED')),
    review_note    VARCHAR(500),                                       -- admin's reason, shown to the seller
    reviewed_by    UUID          REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at    TIMESTAMPTZ,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX seller_profiles_status_created_idx ON seller_profiles (status, created_at DESC);