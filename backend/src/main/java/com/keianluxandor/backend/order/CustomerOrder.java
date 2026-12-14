package com.keianluxandor.backend.order;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "orders")
public class CustomerOrder {

    public static final String CURRENCY = "INR";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "order_number", nullable = false, unique = true, length = 20, updatable = false)
    private String orderNumber;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    @Column(name = "subtotal_paise", nullable = false)
    private long subtotalPaise;

    @Column(name = "shipping_paise", nullable = false)
    private long shippingPaise;

    @Column(name = "discount_paise", nullable = false)
    private long discountPaise;

    // GST is 0 for now; prices are treated as final. Can be calculated later.
    @Column(name = "gst_paise", nullable = false)
    private long gstPaise;

    @Column(name = "total_paise", nullable = false)
    private long totalPaise;

    @Column(nullable = false, length = 3)
    private String currency;

    @Embedded
    private ShippingAddress shippingAddress;

    // Unpaid orders are cancelled after this time and the diamonds go back on sale
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    // ---- V20: shipping and delivery ----

    @Column(name = "shipped_at")
    private Instant shippedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    @Column(length = 60)
    private String courier;

    @Column(name = "tracking_number", length = 60)
    private String trackingNumber;

    @Column(name = "tracking_url", length = 500)
    private String trackingUrl;

    // ---- V23: coupon used by this order (code kept even if the coupon is deleted later) ----

    @Column(name = "coupon_id")
    private UUID couponId;

    @Column(name = "coupon_code", length = 30)
    private String couponCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    @OrderBy("lineNumber")
    private List<OrderItem> items = new ArrayList<>();

    protected CustomerOrder() {
    }

       CustomerOrder(String orderNumber, UUID userId, ShippingAddress shippingAddress, Instant expiresAt,
                  String currency) {
        this.orderNumber = orderNumber;
        this.userId = userId;
        this.shippingAddress = shippingAddress;
        this.expiresAt = expiresAt;
        this.status = OrderStatus.PENDING_PAYMENT;
        this.currency = currency;
    }

    void addItem(UUID productId, UUID variantId, String productSlug, String productName,
                 String sku, String description, String imageUrl, long pricePaise) {
        items.add(new OrderItem(items.size() + 1, productId, variantId, productSlug, productName,
                sku, description, imageUrl, pricePaise));
        subtotalPaise += pricePaise;
        recalculateTotal();
    }

    // Must match the database rule orders_total_chk
    private void recalculateTotal() {
        totalPaise = subtotalPaise + shippingPaise + gstPaise - discountPaise;
    }

    // Only an unpaid order can be cancelled this way
    void cancel(String reason, Instant now) {
        if (status != OrderStatus.PENDING_PAYMENT) {
            throw new IllegalStateException("Only unpaid orders can be cancelled");
        }
        this.status = OrderStatus.CANCELLED;
        this.cancelledAt = now;
        this.cancelReason = reason;
    }

   // Payment confirmed by Razorpay
void markPaid(Instant now) {
    if (status != OrderStatus.PENDING_PAYMENT) {
        throw new IllegalStateException("Only unpaid orders can be marked as paid");
    }

    this.status = OrderStatus.PAID;
    this.paidAt = now;
}

// Admin: the parcel has left with the courier
public void markShipped(String courier, String trackingNumber, String trackingUrl, Instant now) {
    if (status != OrderStatus.PAID) {
        throw new IllegalStateException("Only paid orders can be shipped");
    }
    this.status = OrderStatus.SHIPPED;
    this.courier = courier;
    this.trackingNumber = trackingNumber;
    this.trackingUrl = trackingUrl;
    this.shippedAt = now;
}

// Admin: the courier has delivered the parcel
public void markDelivered(Instant now) {
    if (status != OrderStatus.SHIPPED) {
        throw new IllegalStateException("Only shipped orders can be marked delivered");
    }
    this.status = OrderStatus.DELIVERED;
    this.deliveredAt = now;
}

// Admin: cancels a paid order that has not shipped. The payment is refunded separately.
public void cancelPaid(String reason, Instant now) {
    if (status != OrderStatus.PAID) {
        throw new IllegalStateException("Only paid orders that have not shipped can be cancelled this way");
    }
    this.status = OrderStatus.CANCELLED;
    this.cancelledAt = now;
    this.cancelReason = reason;
}

// All money for this order has been returned (cancelled after payment, or fully refunded return)
public void markRefunded(Instant now) {
    if (status != OrderStatus.CANCELLED && status != OrderStatus.DELIVERED && status != OrderStatus.PAID) {
        throw new IllegalStateException("This order can't be marked refunded");
    }
    this.status = OrderStatus.REFUNDED;
    this.refundedAt = now;
}

// Coupon discount, set once when the order is placed (before it is saved)
void applyCoupon(UUID couponId, String couponCode, long discountPaise) {
    if (discountPaise < 0 || discountPaise > subtotalPaise) {
        throw new IllegalArgumentException("Discount can't be more than the subtotal");
    }
    this.couponId = couponId;
    this.couponCode = couponCode;
    this.discountPaise = discountPaise;
    recalculateTotal();
}

// Payment arrived after the order had expired, and its diamonds could be reserved again
void reopenAsPaid(Instant now) {
    if (status != OrderStatus.CANCELLED) {
        throw new IllegalStateException("Only cancelled orders can be reopened");
    }

    this.status = OrderStatus.PAID;
    this.paidAt = now;
    this.cancelledAt = null;
    this.cancelReason = null;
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
    public String getOrderNumber() { return orderNumber; }
    public UUID getUserId() { return userId; }
    public OrderStatus getStatus() { return status; }
    public long getSubtotalPaise() { return subtotalPaise; }
    public long getShippingPaise() { return shippingPaise; }
    public long getDiscountPaise() { return discountPaise; }
    public long getGstPaise() { return gstPaise; }
    public long getTotalPaise() { return totalPaise; }
    public String getCurrency() { return currency; }
    public ShippingAddress getShippingAddress() { return shippingAddress; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getPaidAt() { return paidAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public String getCancelReason() { return cancelReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<OrderItem> getItems() { return Collections.unmodifiableList(items); }
    public Instant getShippedAt() { return shippedAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public Instant getRefundedAt() { return refundedAt; }
    public String getCourier() { return courier; }
    public String getTrackingNumber() { return trackingNumber; }
    public String getTrackingUrl() { return trackingUrl; }
    public UUID getCouponId() { return couponId; }
    public String getCouponCode() { return couponCode; }
}