package com.keianluxandor.backend.returns;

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

// A customer's request to return a delivered order.
// REQUESTED -> APPROVED -> RECEIVED -> REFUNDED, or REJECTED (from REQUESTED or APPROVED).
@Entity
@Table(name = "returns")
public class OrderReturn {

    public enum Status { REQUESTED, APPROVED, RECEIVED, REFUNDED, REJECTED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "return_number", nullable = false, unique = true, length = 20, updatable = false)
    private String returnNumber;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(nullable = false, length = 100, updatable = false)
    private String reason;

    @Column(nullable = false, length = 2000, updatable = false)
    private String details;

    @Column(name = "refund_paise")
    private Long refundPaise;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected OrderReturn() {
    }

    OrderReturn(String returnNumber, UUID orderId, UUID userId, String reason, String details) {
        this.returnNumber = returnNumber;
        this.orderId = orderId;
        this.userId = userId;
        this.reason = reason;
        this.details = details;
        this.status = Status.REQUESTED;
    }

    void moveTo(Status next) {
        boolean allowed = switch (next) {
            case APPROVED -> status == Status.REQUESTED;
            case REJECTED -> status == Status.REQUESTED || status == Status.APPROVED;
            case RECEIVED -> status == Status.APPROVED;
            case REFUNDED -> status == Status.RECEIVED;
            case REQUESTED -> false;
        };
        if (!allowed) {
            throw new IllegalStateException("A return that is " + status + " can't become " + next);
        }
        this.status = next;
    }

    void setRefundPaise(long refundPaise) {
        this.refundPaise = refundPaise;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.requestedAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getReturnNumber() { return returnNumber; }
    public UUID getOrderId() { return orderId; }
    public UUID getUserId() { return userId; }
    public Status getStatus() { return status; }
    public String getReason() { return reason; }
    public String getDetails() { return details; }
    public Long getRefundPaise() { return refundPaise; }
    public Instant getRequestedAt() { return requestedAt; }
}
