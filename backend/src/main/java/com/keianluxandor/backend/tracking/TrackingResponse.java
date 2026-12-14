package com.keianluxandor.backend.tracking;

import java.time.Instant;
import java.util.List;

import com.keianluxandor.backend.order.OrderStatus;
import com.keianluxandor.backend.order.ShipmentResponse;

// Public order tracking: no prices, no full address
public record TrackingResponse(
        String orderNumber,
        OrderStatus status,
        Instant placedAt,
        DeliverTo deliverTo,
        ShipmentResponse shipment,
        List<Step> timeline) {

    public record DeliverTo(String city, String pincode, String countryCode) {
    }

    public record Step(OrderStatus status, Instant at) {
    }
}
