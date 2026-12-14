package com.keianluxandor.backend.coupon;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

// A discount code. PERCENT: value is 1-100. FLAT: value is in cents of the store currency.
@Entity
@Table(name = "coupons")
public class Coupon {

    public enum Type { PERCENT, FLAT }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 200)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Type type;

    @Column(nullable = false)
    private long value;

    @Column(name = "min_order_paise", nullable = false)
    private long minOrderPaise;

    @Column(name = "max_discount_paise")
    private Long maxDiscountPaise;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "usage_limit")
    private Integer usageLimit;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Coupon() {
    }

    Coupon(CouponRequest request) {
        apply(request);
    }

    void apply(CouponRequest r) {
        this.code = r.code();
        this.description = r.description() == null ? "" : r.description();
        this.type = r.type();
        this.value = r.value();
        this.minOrderPaise = r.minOrderPaise() == null ? 0 : r.minOrderPaise();
        this.maxDiscountPaise = r.type() == Type.PERCENT ? r.maxDiscountPaise() : null;
        this.startsAt = r.startsAt();
        this.endsAt = r.endsAt();
        this.usageLimit = r.usageLimit();
        this.active = r.active() == null || r.active();
    }

    // Discount for this subtotal, before the "at least 1.00 left to pay" rule (see CouponService)
    long discountFor(long subtotalPaise) {
        long discount = switch (type) {
            case PERCENT -> Math.floorDiv(subtotalPaise * value, 100);
            case FLAT -> value;
        };
        if (maxDiscountPaise != null) {
            discount = Math.min(discount, maxDiscountPaise);
        }
        return Math.max(0, Math.min(discount, subtotalPaise));
    }

    boolean isLiveAt(Instant now) {
        return active && !now.isBefore(startsAt) && (endsAt == null || now.isBefore(endsAt));
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getDescription() { return description; }
    public Type getType() { return type; }
    public long getValue() { return value; }
    public long getMinOrderPaise() { return minOrderPaise; }
    public Long getMaxDiscountPaise() { return maxDiscountPaise; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public Integer getUsageLimit() { return usageLimit; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
}
