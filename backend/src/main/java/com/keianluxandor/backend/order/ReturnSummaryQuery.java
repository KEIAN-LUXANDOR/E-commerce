package com.keianluxandor.backend.order;

import java.sql.Timestamp;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

// Latest return request of each order. Plain SQL, so the order package doesn't depend on the returns package.
@Component
public class ReturnSummaryQuery {

    private final NamedParameterJdbcTemplate jdbc;

    public ReturnSummaryQuery(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<UUID, ReturnSummaryResponse> latestFor(Collection<UUID> orderIds) {
        Map<UUID, ReturnSummaryResponse> result = new HashMap<>();
        if (orderIds.isEmpty()) {
            return result;
        }
        jdbc.query("""
                SELECT DISTINCT ON (order_id) order_id, return_number, status, requested_at
                FROM returns WHERE order_id IN (:ids)
                ORDER BY order_id, requested_at DESC
                """, new MapSqlParameterSource("ids", List.copyOf(orderIds)), rs -> {
                    Timestamp at = rs.getTimestamp("requested_at");
                    result.put(rs.getObject("order_id", UUID.class), new ReturnSummaryResponse(
                            rs.getString("return_number"), rs.getString("status"),
                            at == null ? null : at.toInstant()));
                });
        return result;
    }

    public ReturnSummaryResponse latestFor(UUID orderId) {
        return latestFor(List.of(orderId)).get(orderId);
    }
}
