package com.keianluxandor.backend.returns;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.keianluxandor.backend.auth.AuthUser;
import com.keianluxandor.backend.common.BadRequestException;
import com.keianluxandor.backend.common.ConflictException;
import com.keianluxandor.backend.common.NotFoundException;
import com.keianluxandor.backend.common.PageResponse;
import com.keianluxandor.backend.order.CustomerOrder;
import com.keianluxandor.backend.order.OrderEmailService;
import com.keianluxandor.backend.order.OrderItemResponse;
import com.keianluxandor.backend.order.OrderRepository;
import com.keianluxandor.backend.order.OrderService;
import com.keianluxandor.backend.order.OrderStatus;
import com.keianluxandor.backend.order.ReturnSummaryResponse;
import com.keianluxandor.backend.order.ShipmentResponse;
import com.keianluxandor.backend.payment.Refund;
import com.keianluxandor.backend.payment.RefundService;
import com.keianluxandor.backend.user.User;
import com.keianluxandor.backend.user.UserRepository;

// Returns: the customer asks within the return window after delivery; an admin approves (or rejects),
// receives the diamond back (it goes back on sale), then refunds. The refund goes out through Razorpay
// automatically. EU and UK buyers have 14 days by law; the store's window (default 30 days) covers it.
@Service
public class ReturnService {

    private static final int MAX_PAGE_SIZE = 100;

    private final OrderReturnRepository returnRepository;
    private final ReturnEventRepository eventRepository;
    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final UserRepository userRepository;
    private final RefundService refundService;
    private final OrderEmailService emails;
    private final int windowDays;

    public ReturnService(OrderReturnRepository returnRepository,
                         ReturnEventRepository eventRepository,
                         OrderRepository orderRepository,
                         OrderService orderService,
                         UserRepository userRepository,
                         RefundService refundService,
                         OrderEmailService emails,
                         @Value("${app.returns.window-days:30}") int windowDays) {
        this.returnRepository = returnRepository;
        this.eventRepository = eventRepository;
        this.orderRepository = orderRepository;
        this.orderService = orderService;
        this.userRepository = userRepository;
        this.refundService = refundService;
        this.emails = emails;
        this.windowDays = windowDays;
    }

    // ---------- customer ----------

    @Transactional
    public ReturnSummaryResponse request(UUID userId, String orderNumber, String reason, String details) {
        String cleanReason = reason == null ? "" : reason.replaceAll("[\\r\\n]+", " ").trim();
        String cleanDetails = details == null ? "" : details.trim();
        if (cleanReason.isEmpty()) {
            throw new BadRequestException("Please choose a reason for the return.");
        }
        if (cleanReason.length() > 100 || cleanDetails.length() > 2000) {
            throw new BadRequestException("The reason can be at most 100 characters and the details 2000.");
        }

        CustomerOrder order = orderRepository.findByOrderNumberAndUserIdForUpdate(orderNumber, userId)
                .orElseThrow(() -> new NotFoundException("Order not found."));
        if (order.getStatus() != OrderStatus.DELIVERED || order.getDeliveredAt() == null) {
            throw new ConflictException("A return can be requested once the order has been delivered.");
        }
        if (Instant.now().isAfter(order.getDeliveredAt().plus(Duration.ofDays(windowDays)))) {
            throw new ConflictException("The " + windowDays + "-day return period for this order has ended.");
        }
        boolean open = returnRepository.findByOrderIdOrderByRequestedAtDesc(order.getId()).stream()
                .anyMatch(r -> r.getStatus() != OrderReturn.Status.REJECTED);
        if (open) {
            throw new ConflictException("A return has already been requested for this order.");
        }

        OrderReturn saved;
        try {
            saved = returnRepository.saveAndFlush(new OrderReturn("RT" + returnRepository.nextReturnNumber(),
                    order.getId(), userId, cleanReason, cleanDetails));
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("A return has already been requested for this order.");
        }
        eventRepository.save(new ReturnEvent(saved.getId(), OrderReturn.Status.REQUESTED, "Customer", null));
        emails.sendToCustomer(order.getId(), "Return request " + saved.getReturnNumber() + " received",
                "We have received your return request " + saved.getReturnNumber() + " for order "
                        + order.getOrderNumber() + ".\n\nOur team will review it within 2 working days and email you "
                        + "the next steps, including how to send the diamond back insured.");
        return new ReturnSummaryResponse(saved.getReturnNumber(), saved.getStatus().name(), saved.getRequestedAt());
    }

    // ---------- admin ----------

    @Transactional(readOnly = true)
    public PageResponse<AdminReturnResponse> list(OrderReturn.Status status, int page, int size) {
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        Page<OrderReturn> result = status == null
                ? returnRepository.findAllByOrderByRequestedAtDesc(pageRequest)
                : returnRepository.findByStatusOrderByRequestedAtDesc(status, pageRequest);
        return new PageResponse<>(result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AdminReturnResponse get(UUID id) {
        return toResponse(returnRepository.findById(id).orElseThrow(() -> new NotFoundException("Return not found.")));
    }

    @Transactional
    public AdminReturnResponse approve(UUID id, String note, AuthUser admin) {
        OrderReturn r = lock(id);
        move(r, OrderReturn.Status.APPROVED, note, admin);
        emails.sendToCustomer(r.getOrderId(), "Return " + r.getReturnNumber() + " approved",
                "Your return " + r.getReturnNumber() + " has been approved.\n\n"
                        + "We will email you the insured shipping label and packing instructions shortly. "
                        + "Please keep the grading certificate with the diamond."
                        + (blank(note) ? "" : "\n\nNote from our team: " + note.trim()));
        return toResponse(r);
    }

    @Transactional
    public AdminReturnResponse reject(UUID id, String note, AuthUser admin) {
        if (blank(note)) {
            throw new BadRequestException("Please write why the return is not accepted; the customer will see it.");
        }
        OrderReturn r = lock(id);
        move(r, OrderReturn.Status.REJECTED, note, admin);
        emails.sendToCustomer(r.getOrderId(), "Return " + r.getReturnNumber() + " not accepted",
                "We're sorry, but we can't accept return " + r.getReturnNumber() + ".\n\nReason: " + note.trim()
                        + "\n\nIf you have questions, just reply to this email.");
        return toResponse(r);
    }

    // The diamond is back with us: it goes back on sale
    @Transactional
    public AdminReturnResponse receive(UUID id, String note, AuthUser admin) {
        OrderReturn r = lock(id);
        move(r, OrderReturn.Status.RECEIVED, note, admin);
        CustomerOrder order = orderRepository.findByIdForUpdate(r.getOrderId()).orElseThrow();
        orderService.releaseStock(order);
        return toResponse(r);
    }

    // Sends the refund through Razorpay (to the original payment method)
    @Transactional
    public AdminReturnResponse refund(UUID id, Long refundPaise, String note, AuthUser admin) {
        if (refundPaise == null || refundPaise <= 0) {
            throw new BadRequestException("Enter the amount to refund.");
        }
        OrderReturn r = lock(id);
        if (r.getStatus() != OrderReturn.Status.RECEIVED) {
            throw new ConflictException("Refund the return once the diamond has been received.");
        }
        UUID refundId = refundService.requestForOrder(r.getOrderId(), refundPaise, Refund.Reason.RETURN, r.getId(),
                adminName(admin));
        r.setRefundPaise(refundPaise);
        move(r, OrderReturn.Status.REFUNDED, note, admin);
        refundService.sendAfterCommit(refundId);
        return toResponse(r);
    }

    private void move(OrderReturn r, OrderReturn.Status next, String note, AuthUser admin) {
        try {
            r.moveTo(next);
        } catch (IllegalStateException e) {
            throw new ConflictException("This return is " + r.getStatus() + " and can't be marked " + next + ".");
        }
        eventRepository.save(new ReturnEvent(r.getId(), next, adminName(admin), note));
    }

    private OrderReturn lock(UUID id) {
        return returnRepository.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Return not found."));
    }

    private String adminName(AuthUser admin) {
        return userRepository.findById(admin.id()).map(User::getFullName).orElse(admin.email());
    }

    private AdminReturnResponse toResponse(OrderReturn r) {
        CustomerOrder order = orderRepository.findById(r.getOrderId()).orElseThrow();
        User user = userRepository.findById(r.getUserId()).orElse(null);
        List<AdminReturnResponse.HistoryEntry> history = eventRepository.findByReturnIdOrderByCreatedAtAsc(r.getId())
                .stream().map(e -> new AdminReturnResponse.HistoryEntry(e.getStatus(), e.getCreatedAt(),
                        e.getActorName(), e.getNote())).toList();
        return new AdminReturnResponse(r.getId(), r.getReturnNumber(), order.getOrderNumber(), r.getStatus(),
                r.getReason(), r.getDetails(), r.getRequestedAt(),
                user == null ? null : user.getFullName(), user == null ? null : user.getEmail(),
                order.getItems().stream().map(OrderItemResponse::from).toList(),
                r.getRefundPaise(), order.getCurrency(), ShipmentResponse.of(order), history);
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }
}
