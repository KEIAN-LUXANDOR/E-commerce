package com.keianluxandor.backend.payment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface RefundRepository extends JpaRepository<Refund, UUID> {

    List<Refund> findByOrderIdOrderByCreatedAtAsc(UUID orderId);

    List<Refund> findByPaymentId(UUID paymentId);

    Optional<Refund> findByProviderRefundId(String providerRefundId);

    // Refunds still waiting to be sent to Razorpay
    List<Refund> findTop50ByStatusAndAttemptsLessThanOrderByCreatedAtAsc(Refund.Status status, int maxAttempts);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Refund r WHERE r.id = :id")
    Optional<Refund> findByIdForUpdate(@Param("id") UUID id);

    // Money already given back (or on its way) for a payment, so we never refund more than was paid
    @Query("SELECT COALESCE(SUM(r.amountPaise), 0) FROM Refund r WHERE r.paymentId = :paymentId AND r.status IN :statuses")
    long sumByPaymentAndStatus(@Param("paymentId") UUID paymentId, @Param("statuses") Collection<Refund.Status> statuses);
}
