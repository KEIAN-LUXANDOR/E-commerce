package com.keianluxandor.backend.coupon;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.keianluxandor.backend.auth.AuthUser;
import com.keianluxandor.backend.cart.CartResponse;
import com.keianluxandor.backend.cart.CartService;

import jakarta.validation.Valid;

@RestController
public class CouponController {

    public record ApplyCouponRequest(String code) {
    }

    private final CouponService couponService;
    private final CartService cartService;

    public CouponController(CouponService couponService, CartService cartService) {
        this.couponService = couponService;
        this.cartService = cartService;
    }

    // ---------- customer: coupon in the cart (returns the updated cart) ----------

    @PostMapping("/api/v1/account/cart/coupon")
    public CartResponse apply(@AuthenticationPrincipal AuthUser user, @RequestBody ApplyCouponRequest request) {
        long subtotal = cartService.getCart(user.id()).subtotalPaise();
        couponService.applyToCart(user.id(), request == null ? null : request.code(), subtotal);
        return cartService.getCart(user.id());
    }

    @DeleteMapping("/api/v1/account/cart/coupon")
    public CartResponse remove(@AuthenticationPrincipal AuthUser user) {
        couponService.removeFromCart(user.id());
        return cartService.getCart(user.id());
    }

    // ---------- admin (everything under /api/v1/admin/** is ADMIN-only) ----------

    @GetMapping("/api/v1/admin/coupons")
    public List<CouponResponse> list() {
        return couponService.list();
    }

    @PostMapping("/api/v1/admin/coupons")
    @ResponseStatus(HttpStatus.CREATED)
    public CouponResponse create(@Valid @RequestBody CouponRequest request) {
        return couponService.create(request);
    }

    @PutMapping("/api/v1/admin/coupons/{id}")
    public CouponResponse update(@PathVariable UUID id, @Valid @RequestBody CouponRequest request) {
        return couponService.update(id, request);
    }

    @DeleteMapping("/api/v1/admin/coupons/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        couponService.delete(id);
    }
}
