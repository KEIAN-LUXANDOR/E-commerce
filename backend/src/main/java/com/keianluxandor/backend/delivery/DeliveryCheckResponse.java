package com.keianluxandor.backend.delivery;

// Answer to "do you deliver to this postal code?". city/state are null: we don't keep a postal-code directory.
public record DeliveryCheckResponse(
        String pincode,
        String countryCode,
        boolean serviceable,
        String city,
        String state,
        Integer minDays,
        Integer maxDays,
        String note) {
}
