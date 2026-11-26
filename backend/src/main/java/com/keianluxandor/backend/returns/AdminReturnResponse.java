package com.keianluxandor.backend.returns;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.keianluxandor.backend.order.OrderItemResponse;
import com.keianluxandor.backend.order.ShipmentResponse;

public record AdminReturnResponse(
        UUID id,
        String returnNumber,
        String orderNumber,
        OrderReturn.Status status,
        String reason,
        String details,
        Instant requestedAt,
        String customerName,
        String customerEmail,
        List<OrderItemResponse> items,
        Long refundPaise,
        String currency,
        ShipmentResponse shipment,
        List<HistoryEntry> history) {

    public record HistoryEntry(OrderReturn.Status status, Instant at, String by, String note) {
    }
}
