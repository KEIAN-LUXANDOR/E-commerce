-- V21: extra certificate details the admin diamond editor can fill in (all optional)
ALTER TABLE diamond_details
    ADD COLUMN certificate_url    VARCHAR(1000),
    ADD COLUMN laser_inscription  BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN girdle             VARCHAR(60),
    ADD COLUMN culet              VARCHAR(30);

-- Admin search by SKU and "was this diamond ever ordered?"
CREATE INDEX order_items_product_idx ON order_items (product_id);
CREATE INDEX product_variants_sku_lower_idx ON product_variants (LOWER(sku));
