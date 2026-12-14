package com.keianluxandor.backend.order;

import java.time.Instant;

// The return request of an order, as shown on the customer's order page.
// status: REQUESTED, APPROVED, RECEIVED, REFUNDED or REJECTED (see the returns package).
public record ReturnSummaryResponse(String returnNumber, String status, Instant requestedAt) {
}
