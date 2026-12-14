package com.keianluxandor.backend.coupon;

import java.time.Instant;
import java.util.Locale;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

// Admin: create or change a coupon. Money in cents of the store currency.
public record CouponRequest(
        @NotBlank(message = "Code is required")
        @Pattern(regexp = "^[A-Z0-9_-]{3,30}$", message = "Code: 3-30 capital letters, digits, - or _")
        String code,

        @Size(max = 200, message = "Description must be at most 200 characters")
        String description,

        @NotNull(message = "Type is required")
        Coupon.Type type,

        @Positive(message = "Value must be more than 0")
        long value,

        @Min(value = 0, message = "Minimum order can't be negative")
        Long minOrderPaise,

        @Positive(message = "Maximum discount must be more than 0")
        Long maxDiscountPaise,

        @NotNull(message = "Start date is required")
        Instant startsAt,

        Instant endsAt,

        @Positive(message = "Usage limit must be more than 0")
        Integer usageLimit,

        Boolean active) {

    public CouponRequest {
        code = code == null ? null : code.trim().toUpperCase(Locale.ROOT);
        description = description == null ? null : description.trim();
    }
}
