package com.keianluxandor.backend.coupon;

import java.time.Instant;
import java.util.UUID;

// usedCount: paid orders that used this coupon
public record CouponResponse(
        UUID id,
        String code,
        String description,
        Coupon.Type type,
        long value,
        long minOrderPaise,
        Long maxDiscountPaise,
        Instant startsAt,
        Instant endsAt,
        Integer usageLimit,
        long usedCount,
        boolean active) {

    static CouponResponse from(Coupon c, long usedCount) {
        return new CouponResponse(c.getId(), c.getCode(), c.getDescription(), c.getType(), c.getValue(),
                c.getMinOrderPaise(), c.getMaxDiscountPaise(), c.getStartsAt(), c.getEndsAt(),
                c.getUsageLimit(), usedCount, c.isActive());
    }
}
