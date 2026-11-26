package com.keianluxandor.backend.payment;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;

import com.keianluxandor.backend.common.ConflictException;
import com.keianluxandor.backend.order.CustomerOrder;
import com.keianluxandor.backend.order.OrderEmailService;
import com.keianluxandor.backend.order.OrderHistory;
import com.keianluxandor.backend.order.OrderRepository;
import com.keianluxandor.backend.order.OrderStatus;

// Automatic refunds through Razorpay.
//  1. request...(): saves a REQUESTED refund in the caller's transaction (checks we never refund more than was paid).
//  2. send(): after that transaction is saved, asks Razorpay to refund. No database lock is held while waiting.
//     Temporary problems (network, Razorpay busy) leave it REQUESTED; the job below tries again every 5 minutes.
//     Razorpay refusing it (e.g. already fully refunded) marks it FAILED for an admin to look at.
//  3. Razorpay's webhook (refund.processed / refund.failed) confirms the result.
@Service
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);
    static final int MAX_ATTEMPTS = 10;
    private static final List<Refund.Status> COUNTED = List.of(
            Refund.Status.REQUESTED, Refund.Status.PENDING, Refund.Status.PROCESSED);

    private final RefundRepository refundRepository;
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final OrderHistory history;
    private final OrderEmailService orderEmailService;
    private final RazorpayClient razorpay;
    private final TransactionTemplate tx;

    public RefundService(RefundRepository refundRepository,
                         PaymentRepository paymentRepository,
                         OrderRepository orderRepository,
                         OrderHistory history,
                         OrderEmailService orderEmailService,
                         RazorpayClient razorpay,
                         PlatformTransactionManager transactionManager) {
        this.refundRepository = refundRepository;
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.history = history;
        this.orderEmailService = orderEmailService;
        this.razorpay = razorpay;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // Refund for an order's successful payment (cancel after payment, or a return).
    // amountPaise null = everything not yet refunded. Returns the new refund's id (send it after commit).
    @Transactional
    public UUID requestForOrder(UUID orderId, Long amountPaise, Refund.Reason reason, UUID returnId, String requestedBy) {
        Payment paid = paymentRepository.findFirstByOrderIdAndStatusIn(orderId, List.of(PaymentStatus.PAID))
                .orElseThrow(() -> new ConflictException("This order has no successful payment to refund."));
        Payment locked = paymentRepository.findByIdForUpdate(paid.getId()).orElseThrow();
        long left = locked.getAmountPaise() - refundRepository.sumByPaymentAndStatus(locked.getId(), COUNTED);
        long amount = amountPaise == null ? left : amountPaise;
        if (amount <= 0 || amount > left) {
            throw new ConflictException("The refund can be at most " + left + " (in cents) for this payment.");
        }
        return refundRepository.save(new Refund(locked, amount, reason, returnId, requestedBy)).getId();
    }

    // Full refund of a payment the order couldn't take (paid twice, or paid after the order expired).
    // The payment row must already be locked. Sent to Razorpay once the caller's transaction is saved.
    @Transactional
    public void requestForUnusablePayment(Payment payment, Refund.Reason reason) {
        long left = payment.getAmountPaise() - refundRepository.sumByPaymentAndStatus(payment.getId(), COUNTED);
        if (left <= 0) {
            return;
        }
        UUID id = refundRepository.save(new Refund(payment, left, reason, null, "System")).getId();
        sendAfterCommit(id);
    }

    public void sendAfterCommit(UUID refundId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(refundId);
                }
            });
        } else {
            send(refundId);
        }
    }

    // Asks Razorpay to refund. Safe to call more than once: a refund already accepted is skipped,
    // and a retry first looks for a refund Razorpay may have created during an earlier, interrupted try.
    public void send(UUID refundId) {
        Refund refund = tx.execute(s -> refundRepository.findById(refundId).orElse(null));
        if (refund == null || refund.getStatus() != Refund.Status.REQUESTED) {
            return;
        }
        if (!razorpay.isConfigured()) {
            tx.executeWithoutResult(s -> refundRepository.findByIdForUpdate(refundId)
                    .ifPresent(r -> r.triedAndWillRetry("Razorpay keys are not set")));
            return;
        }
        Payment payment = tx.execute(s -> paymentRepository.findById(refund.getPaymentId()).orElseThrow());
        String ourId = refund.getId().toString();

        RazorpayClient.RazorpayRefund result;
        try {
            result = refund.getAttempts() > 0 ? razorpay.findRefund(payment.getProviderPaymentId(), ourId) : null;
            if (result == null) {
                result = razorpay.createRefund(payment.getProviderPaymentId(), refund.getAmountPaise(), ourId);
            }
        } catch (HttpClientErrorException e) {
            String error = "Razorpay " + e.getStatusCode().value() + ": " + e.getResponseBodyAsString();
            boolean temporary = e.getStatusCode().value() == 429;
            log.error("Refund {} for payment {} {}: {}", refundId, payment.getProviderPaymentId(),
                    temporary ? "will be retried" : "was refused", error);
            tx.executeWithoutResult(s -> refundRepository.findByIdForUpdate(refundId).ifPresent(r -> {
                if (temporary) {
                    r.triedAndWillRetry(error);
                } else {
                    r.tried();
                    r.failed(error);
                }
            }));
            return;
        } catch (RuntimeException e) {
            log.warn("Refund {} could not reach Razorpay, will retry: {}", refundId, e.getMessage());
            tx.executeWithoutResult(s -> refundRepository.findByIdForUpdate(refundId)
                    .ifPresent(r -> r.triedAndWillRetry(e.getMessage())));
            return;
        }

        RazorpayClient.RazorpayRefund accepted = result;
        tx.executeWithoutResult(s -> refundRepository.findByIdForUpdate(refundId).ifPresent(r -> {
            if (r.getStatus() != Refund.Status.REQUESTED) {
                return;
            }
            r.tried();
            boolean processed = "processed".equalsIgnoreCase(accepted.status());
            r.accepted(accepted.id(), processed);
            log.info("Refund {} accepted by Razorpay as {} ({})", refundId, accepted.id(), accepted.status());
            if (r.getReason() == Refund.Reason.ORDER_CANCELLED || r.getReason() == Refund.Reason.RETURN) {
                orderEmailService.sendRefundStarted(r.getOrderId(), r.getAmountPaise());
            }
            if (processed) {
                afterProcessed(r);
            }
        }));
    }

    // Every 5 minutes: send refunds that are still waiting (Razorpay was down, keys missing, app restarted...)
    @Scheduled(fixedDelay = 300_000, initialDelay = 120_000)
    public void retryWaiting() {
        List<UUID> waiting = tx.execute(s -> refundRepository
                .findTop50ByStatusAndAttemptsLessThanOrderByCreatedAtAsc(Refund.Status.REQUESTED, MAX_ATTEMPTS)
                .stream().map(Refund::getId).toList());
        if (waiting != null) {
            waiting.forEach(this::send);
        }
    }

    // Webhook from Razorpay (signature already checked). event: refund.processed or refund.failed.
    @Transactional
    public void onRefundWebhook(String event, String providerRefundId, String ourRefundId) {
        Refund refund = (providerRefundId == null ? null
                : refundRepository.findByProviderRefundId(providerRefundId).orElse(null));
        if (refund == null && ourRefundId != null) {
            try {
                refund = refundRepository.findById(UUID.fromString(ourRefundId)).orElse(null);
            } catch (IllegalArgumentException ignored) {
                // not one of our ids
            }
        }
        if (refund == null) {
            log.info("Webhook {} for a refund we didn't start ({}): ignored", event, providerRefundId);
            return;
        }
        Refund locked = refundRepository.findByIdForUpdate(refund.getId()).orElseThrow();
        if ("refund.processed".equals(event)) {
            if (locked.getStatus() == Refund.Status.PROCESSED) {
                return;
            }
            if (locked.getProviderRefundId() == null && providerRefundId != null) {
                locked.accepted(providerRefundId, true);
            } else {
                locked.processed();
            }
            afterProcessed(locked);
        } else if ("refund.failed".equals(event)) {
            locked.failed("Razorpay reported the refund as failed");
            log.error("Refund {} ({}) FAILED at Razorpay: an admin must refund it by hand", locked.getId(), providerRefundId);
        }
    }

    // A refund is done: mark the payment refunded once all of it is back,
    // and the order REFUNDED once all of its money is back.
    private void afterProcessed(Refund refund) {
        Payment payment = paymentRepository.findByIdForUpdate(refund.getPaymentId()).orElseThrow();
        long done = refundRepository.sumByPaymentAndStatus(payment.getId(), List.of(Refund.Status.PROCESSED));
        if (done >= payment.getAmountPaise()) {
            payment.markRefunded();
        }
        if (refund.getReason() != Refund.Reason.ORDER_CANCELLED && refund.getReason() != Refund.Reason.RETURN) {
            return;
        }
        CustomerOrder order = orderRepository.findByIdForUpdate(refund.getOrderId()).orElseThrow();
        boolean refundable = order.getStatus() == OrderStatus.CANCELLED
                || order.getStatus() == OrderStatus.DELIVERED
                || order.getStatus() == OrderStatus.PAID;
        if (refundable && done >= order.getTotalPaise()) {
            order.markRefunded(Instant.now());
            history.record(order.getId(), OrderStatus.REFUNDED, null, OrderHistory.RAZORPAY, null);
        }
    }

    @Transactional(readOnly = true)
    public List<Refund> forOrder(UUID orderId) {
        return refundRepository.findByOrderIdOrderByCreatedAtAsc(orderId);
    }
}
