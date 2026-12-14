package com.keianluxandor.backend.coupon;

import java.util.UUID;

// A coupon that is valid for the cart right now, and how much it takes off
public record AppliedCoupon(UUID couponId, String code, String description, long discountPaise) {
}
