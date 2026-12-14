package com.keianluxandor.backend.order;

import java.time.Instant;

// Courier and tracking details of a shipped order. null until the order is shipped.
public record ShipmentResponse(
        String courier,
        String trackingNumber,
        String trackingUrl,
        Instant shippedAt,
        Instant deliveredAt) {

    public static ShipmentResponse of(CustomerOrder order) {
        if (order.getShippedAt() == null) {
            return null;
        }
        return new ShipmentResponse(order.getCourier(), order.getTrackingNumber(), order.getTrackingUrl(),
                order.getShippedAt(), order.getDeliveredAt());
    }
}
