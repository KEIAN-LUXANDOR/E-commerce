package com.keianluxandor.backend.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Admin: the order has left with the courier
public record ShipRequest(
        @NotBlank(message = "Courier is required")
        @Size(max = 60, message = "Courier must be at most 60 characters")
        String courier,

        @NotBlank(message = "Tracking number is required")
        @Size(max = 60, message = "Tracking number must be at most 60 characters")
        String trackingNumber,

        @Size(max = 500, message = "Tracking link must be at most 500 characters")
        @Pattern(regexp = "^https://\\S+$", message = "Tracking link must start with https://")
        String trackingUrl) {

    public ShipRequest {
        courier = courier == null ? null : courier.trim();
        trackingNumber = trackingNumber == null ? null : trackingNumber.trim();
        trackingUrl = (trackingUrl == null || trackingUrl.isBlank()) ? null : trackingUrl.trim();
    }
}
