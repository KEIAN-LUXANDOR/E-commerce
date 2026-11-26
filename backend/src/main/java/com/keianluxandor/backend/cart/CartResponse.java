package com.keianluxandor.backend.cart;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnore;

// subtotalPaise: live prices of available items. discountPaise: coupon. totalPaise = subtotal - discount.
public record CartResponse(
        List<CartLineResponse> items,
        int itemCount,
        long subtotalPaise,
        boolean hasUnavailableItems,
        Coupon coupon,
        long discountPaise,
        long totalPaise,
        @JsonIgnore UUID couponId) {

    // The coupon applied to the cart, as the website shows it
    public record Coupon(String code, long discountPaise, String description) {
    }
}
