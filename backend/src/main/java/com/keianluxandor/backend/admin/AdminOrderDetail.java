package com.keianluxandor.backend.admin;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.keianluxandor.backend.order.OrderItemResponse;
import com.keianluxandor.backend.order.OrderStatus;
import com.keianluxandor.backend.order.ReturnSummaryResponse;
import com.keianluxandor.backend.order.ShipmentResponse;
import com.keianluxandor.backend.order.ShippingAddress;
import com.keianluxandor.backend.payment.PaymentStatus;
import com.keianluxandor.backend.payment.Refund;

// Everything about one order for the admin screen.
// payment = the successful payment (null if unpaid); payments = every attempt.
public record AdminOrderDetail(
        String orderNumber,
        OrderStatus status,
        Customer customer,
        long subtotalPaise,
        long shippingPaise,
        long discountPaise,
        long gstPaise,
        long totalPaise,
        String currency,
        String couponCode,
        ShippingAddress shippingAddress,
        List<OrderItemResponse> items,
        Payment payment,
        List<PaymentAttempt> payments,
        List<RefundLine> refunds,
        ShipmentResponse shipment,
        ReturnSummaryResponse returnRequest,
        List<HistoryEntry> history,
        List<Note> notes,
        Instant createdAt,
        Instant expiresAt,
        Instant paidAt,
        Instant cancelledAt,
        String cancelReason) {

    public record Customer(UUID id, String fullName, String email, String phone) {
    }

    public record Payment(String razorpayOrderId, String razorpayPaymentId, String method, Instant paidAt) {
    }

    // One Razorpay attempt. razorpayPaymentId is set only when money was received.
    public record PaymentAttempt(
            int attemptNumber,
            String razorpayOrderId,
            String razorpayPaymentId,
            long amountPaise,
            PaymentStatus status,
            String failureReason,
            Instant createdAt) {
    }

    public record RefundLine(
            UUID id,
            long amountPaise,
            String currency,
            Refund.Status status,
            Refund.Reason reason,
            String razorpayRefundId,
            String lastError,
            String requestedBy,
            Instant createdAt) {
    }

    public record HistoryEntry(OrderStatus status, Instant at, String by, String note) {
    }

    public record Note(Instant at, String by, String text) {
    }
}
