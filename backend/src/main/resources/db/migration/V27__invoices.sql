-- V27: one invoice per paid order, numbered in its own sequence (INV-2026-000001)
CREATE SEQUENCE invoice_number_seq START WITH 1;

CREATE TABLE invoices (
    id              UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id        UUID          NOT NULL UNIQUE REFERENCES orders(id),
    invoice_number  VARCHAR(30)   NOT NULL UNIQUE,
    issued_at       TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- Orders paid before this migration get invoices in the order they were paid
INSERT INTO invoices (order_id, invoice_number, issued_at)
SELECT o.id,
       'INV-' || to_char(o.paid_at AT TIME ZONE 'Asia/Kolkata', 'YYYY') || '-' || lpad(nextval('invoice_number_seq')::text, 6, '0'),
       o.paid_at
FROM (SELECT id, paid_at FROM orders WHERE paid_at IS NOT NULL ORDER BY paid_at, id) o;
