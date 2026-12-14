package com.keianluxandor.backend.payment;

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

// Money sent back to a customer through Razorpay (see V20 for the meaning of each status)
@Entity
@Table(name = "refunds")
public class Refund {

    public enum Status { REQUESTED, PENDING, PROCESSED, FAILED }

    public enum Reason { ORDER_CANCELLED, RETURN, DUPLICATE_PAYMENT, LATE_PAYMENT }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "payment_id", nullable = false, updatable = false)
    private UUID paymentId;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "return_id", updatable = false)
    private UUID returnId;

    @Column(name = "provider_refund_id", unique = true, length = 50)
    private String providerRefundId;

    @Column(name = "amount_paise", nullable = false, updatable = false)
    private long amountPaise;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private Reason reason;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "requested_by", nullable = false, length = 100, updatable = false)
    private String requestedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Refund() {
    }

    Refund(Payment payment, long amountPaise, Reason reason, UUID returnId, String requestedBy) {
        this.paymentId = payment.getId();
        this.orderId = payment.getOrderId();
        this.returnId = returnId;
        this.amountPaise = amountPaise;
        this.currency = payment.getCurrency();
        this.reason = reason;
        this.requestedBy = requestedBy;
        this.status = Status.REQUESTED;
    }

    // Razorpay accepted it (status "pending" or already "processed")
    void accepted(String providerRefundId, boolean alreadyProcessed) {
        this.providerRefundId = providerRefundId;
        this.status = alreadyProcessed ? Status.PROCESSED : Status.PENDING;
        this.lastError = null;
    }

    void processed() {
        this.status = Status.PROCESSED;
    }

    void failed(String error) {
        this.status = Status.FAILED;
        this.lastError = cut(error);
    }

    // A try that didn't reach Razorpay or got a temporary error: stays REQUESTED and is tried again
    void triedAndWillRetry(String error) {
        this.attempts++;
        this.lastError = cut(error);
    }

    void tried() {
        this.attempts++;
    }

    private static String cut(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= 500 ? text : text.substring(0, 500);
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
    public UUID getPaymentId() { return paymentId; }
    public UUID getOrderId() { return orderId; }
    public UUID getReturnId() { return returnId; }
    public String getProviderRefundId() { return providerRefundId; }
    public long getAmountPaise() { return amountPaise; }
    public String getCurrency() { return currency; }
    public Status getStatus() { return status; }
    public Reason getReason() { return reason; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }
    public String getRequestedBy() { return requestedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
