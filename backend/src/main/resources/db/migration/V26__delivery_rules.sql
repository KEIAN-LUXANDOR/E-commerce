-- V26: where we deliver and how long it takes, per country (and optionally per postal-code prefix).
-- The most specific rule wins: a matching postal prefix beats the country-wide rule (postal_prefix NULL).
-- Days are working days after dispatch. Change the rows as courier contracts change.
CREATE TABLE delivery_rules (
    id             UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    country_code   VARCHAR(2)    NOT NULL CHECK (country_code ~ '^[A-Z]{2}$'),
    postal_prefix  VARCHAR(10)   CHECK (postal_prefix IS NULL OR postal_prefix ~ '^[A-Z0-9]{1,10}$'),
    serviceable    BOOLEAN       NOT NULL DEFAULT true,
    min_days       INT           CHECK (min_days IS NULL OR min_days > 0),
    max_days       INT           CHECK (max_days IS NULL OR max_days >= min_days),
    note           VARCHAR(200),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX delivery_rules_country_prefix_uk ON delivery_rules (country_code, COALESCE(postal_prefix, ''));

-- Starting values. Replace the days with your courier's real transit times.
INSERT INTO delivery_rules (country_code, min_days, max_days, note) VALUES
    ('IN', 3, 7,  'Insured domestic courier'),
    ('US', 5, 8,  'Insured international courier'),
    ('GB', 5, 8,  'Insured international courier'),
    ('AT', 6, 10, 'Insured international courier'), ('BE', 6, 10, 'Insured international courier'),
    ('BG', 6, 10, 'Insured international courier'), ('HR', 6, 10, 'Insured international courier'),
    ('CY', 6, 10, 'Insured international courier'), ('CZ', 6, 10, 'Insured international courier'),
    ('DK', 6, 10, 'Insured international courier'), ('EE', 6, 10, 'Insured international courier'),
    ('FI', 6, 10, 'Insured international courier'), ('FR', 6, 10, 'Insured international courier'),
    ('DE', 6, 10, 'Insured international courier'), ('GR', 6, 10, 'Insured international courier'),
    ('HU', 6, 10, 'Insured international courier'), ('IE', 6, 10, 'Insured international courier'),
    ('IT', 6, 10, 'Insured international courier'), ('LV', 6, 10, 'Insured international courier'),
    ('LT', 6, 10, 'Insured international courier'), ('LU', 6, 10, 'Insured international courier'),
    ('MT', 6, 10, 'Insured international courier'), ('NL', 6, 10, 'Insured international courier'),
    ('PL', 6, 10, 'Insured international courier'), ('PT', 6, 10, 'Insured international courier'),
    ('RO', 6, 10, 'Insured international courier'), ('SK', 6, 10, 'Insured international courier'),
    ('SI', 6, 10, 'Insured international courier'), ('ES', 6, 10, 'Insured international courier'),
    ('SE', 6, 10, 'Insured international courier');
