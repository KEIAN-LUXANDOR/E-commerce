package com.keianluxandor.backend.admin;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminCustomer(
        UUID id,
        String fullName,
        String email,
        String phone,
        boolean emailVerified,
        String status,
        Instant createdAt,
        long orderCount,
        long totalSpentPaise,
        List<Address> addresses,
        List<AdminOrderSummary> orders) {

    // Same shape as an order's shipping address
    public record Address(String fullName, String phone, String line1, String line2, String landmark,
                          String city, String state, String pincode, String countryCode, boolean isDefault) {
    }
}
