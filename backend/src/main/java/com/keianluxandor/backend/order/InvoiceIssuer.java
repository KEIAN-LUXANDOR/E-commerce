package com.keianluxandor.backend.order;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

// Gives a paid order its invoice number (INV-2026-000123), once.
// Numbers come from their own sequence, in the order orders are paid.
@Component
public class InvoiceIssuer {

    private final JdbcTemplate jdbc;

    public InvoiceIssuer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Call while holding the order's row lock (as confirmPayment does), so two calls can't race.
    // INSERT ... SELECT ... WHERE NOT EXISTS uses a sequence number only when it really inserts: no gaps.
    public void issueIfMissing(UUID orderId) {
        jdbc.update("""
                INSERT INTO invoices (order_id, invoice_number, issued_at)
                SELECT ?, 'INV-' || to_char(now() AT TIME ZONE 'Asia/Kolkata', 'YYYY') || '-'
                          || lpad(nextval('invoice_number_seq')::text, 6, '0'), now()
                WHERE NOT EXISTS (SELECT 1 FROM invoices WHERE order_id = ?)
                """, orderId, orderId);
    }
}
