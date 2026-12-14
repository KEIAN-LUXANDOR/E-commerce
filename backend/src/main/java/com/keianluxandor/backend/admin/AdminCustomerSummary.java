package com.keianluxandor.backend.admin;

import java.time.Instant;
import java.util.UUID;

// orderCount: orders that were paid. totalSpentPaise: paid, shipped and delivered orders (not cancelled or refunded).
public record AdminCustomerSummary(
        UUID id,
        String fullName,
        String email,
        String phone,
        boolean emailVerified,
        String status,
        Instant createdAt,
        long orderCount,
        long totalSpentPaise) {
}
