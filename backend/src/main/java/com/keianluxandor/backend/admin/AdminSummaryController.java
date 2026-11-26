package com.keianluxandor.backend.admin;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// ADMIN only. One request for every number on the dashboard.
@RestController
public class AdminSummaryController {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final JdbcTemplate jdbc;

    public AdminSummaryController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/v1/admin/summary")
    @Transactional(readOnly = true)
    public AdminSummary summary() {
        Timestamp todayStart = Timestamp.from(LocalDate.now(INDIA).atStartOfDay(INDIA).toInstant());
        Timestamp days30 = Timestamp.from(Instant.now().minus(30, ChronoUnit.DAYS));

        return new AdminSummary(
                count("SELECT count(*) FROM orders WHERE status = 'PAID'"),
                count("SELECT count(*) FROM orders WHERE status = 'PENDING_PAYMENT'"),
                total(todayStart),
                total(days30),
                count("""
                        SELECT count(*) FROM products p
                        WHERE p.status = 'ACTIVE' AND EXISTS (SELECT 1 FROM product_variants v
                              WHERE v.product_id = p.id AND v.active AND v.stock_quantity > 0)
                        """),
                count("""
                        SELECT count(*) FROM order_items i JOIN orders o ON o.id = i.order_id
                        WHERE o.paid_at >= ? AND o.status IN ('PAID','SHIPPED','DELIVERED')
                        """, days30),
                count("SELECT count(*) FROM returns WHERE status IN ('REQUESTED','APPROVED','RECEIVED')"),
                count("SELECT (SELECT count(*) FROM enquiries WHERE status = 'NEW') "
                        + "+ (SELECT count(*) FROM contact_messages WHERE status = 'NEW')"),
                count("SELECT count(*) FROM refunds WHERE status IN ('REQUESTED','FAILED')"));
    }

    // Orders paid since this moment that still count as sales
    private AdminSummary.Total total(Timestamp since) {
        return jdbc.queryForObject("""
                SELECT count(*) AS n, COALESCE(sum(total_paise), 0) AS total FROM orders
                WHERE paid_at >= ? AND status IN ('PAID','SHIPPED','DELIVERED')
                """, (rs, i) -> new AdminSummary.Total(rs.getLong("n"), rs.getLong("total")), since);
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }
}
