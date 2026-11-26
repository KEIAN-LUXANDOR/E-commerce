package com.keianluxandor.backend.admin;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.keianluxandor.backend.auth.AuthUser;
import com.keianluxandor.backend.common.ConflictException;
import com.keianluxandor.backend.common.NotFoundException;
import com.keianluxandor.backend.common.PageResponse;
import com.keianluxandor.backend.order.CustomerOrder;
import com.keianluxandor.backend.order.OrderItem;
import com.keianluxandor.backend.order.OrderItemResponse;
import com.keianluxandor.backend.order.OrderEmailService;
import com.keianluxandor.backend.order.OrderHistory;
import com.keianluxandor.backend.order.OrderNote;
import com.keianluxandor.backend.order.OrderNoteRepository;
import com.keianluxandor.backend.order.OrderRepository;
import com.keianluxandor.backend.order.OrderService;
import com.keianluxandor.backend.order.OrderStatus;
import com.keianluxandor.backend.order.ReturnSummaryQuery;
import com.keianluxandor.backend.order.ShipmentResponse;
import com.keianluxandor.backend.payment.Payment;
import com.keianluxandor.backend.payment.PaymentRepository;
import com.keianluxandor.backend.payment.PaymentStatus;
import com.keianluxandor.backend.payment.Refund;
import com.keianluxandor.backend.payment.RefundService;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import com.keianluxandor.backend.user.User;
import com.keianluxandor.backend.user.UserRepository;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

@Service
public class AdminOrderService {

    // Dates in the filter are Indian dates (a day starts at 00:00 IST)
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final int MAX_PAGE_SIZE = 100;

    private final AdminOrderRepository orderRepository;
    private final UserRepository userRepository;
    private final PaymentRepository paymentRepository;
    private final OrderRepository lockingOrderRepository;
    private final OrderService orderService;
    private final OrderHistory history;
    private final OrderNoteRepository noteRepository;
    private final OrderEmailService orderEmailService;
    private final RefundService refundService;
    private final ReturnSummaryQuery returnSummaries;
    private final NamedParameterJdbcTemplate jdbc;

    public AdminOrderService(AdminOrderRepository orderRepository,
                             UserRepository userRepository,
                             PaymentRepository paymentRepository,
                             OrderRepository lockingOrderRepository,
                             OrderService orderService,
                             OrderHistory history,
                             OrderNoteRepository noteRepository,
                             OrderEmailService orderEmailService,
                             RefundService refundService,
                             ReturnSummaryQuery returnSummaries,
                             NamedParameterJdbcTemplate jdbc) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.paymentRepository = paymentRepository;
        this.lockingOrderRepository = lockingOrderRepository;
        this.orderService = orderService;
        this.history = history;
        this.noteRepository = noteRepository;
        this.orderEmailService = orderEmailService;
        this.refundService = refundService;
        this.returnSummaries = returnSummaries;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminOrderSummary> listOrders(OrderStatus status, String q,
                                                      LocalDate from, LocalDate to,
                                                      int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Sort newestFirst = Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"));

        Page<CustomerOrder> result = orderRepository.findAll(
                filter(status, q, from, to), PageRequest.of(safePage, safeSize, newestFirst));

        // Load all customers of this page in one query
        List<UUID> userIds = result.getContent().stream().map(CustomerOrder::getUserId).distinct().toList();
        Map<UUID, User> users = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<AdminOrderSummary> rows = result.getContent().stream()
                .map(order -> {
                    User user = users.get(order.getUserId());
                    List<OrderItem> items = order.getItems();
                    return new AdminOrderSummary(
                            order.getOrderNumber(),
                            order.getStatus(),
                            user == null ? null : user.getFullName(),
                            user == null ? null : user.getEmail(),
                            items.size(),
                            items.isEmpty() ? null : items.get(0).getProductName(),
                            order.getTotalPaise(),
                            order.getCreatedAt(),
                            order.getPaidAt());
                })
                .toList();

        return new PageResponse<>(rows, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AdminOrderDetail getOrder(String orderNumber) {
        CustomerOrder order = orderRepository.findByOrderNumber(normalize(orderNumber))
                .orElseThrow(() -> new NotFoundException("Order not found."));
        return detail(order);
    }

    // ---------- actions ----------

    @Transactional
    public AdminOrderDetail ship(String orderNumber, ShipRequest request, AuthUser admin) {
        CustomerOrder order = lock(orderNumber);
        if (order.getStatus() != OrderStatus.PAID) {
            throw new ConflictException("Only paid orders can be shipped. This order is " + order.getStatus() + ".");
        }
        order.markShipped(request.courier(), request.trackingNumber(), request.trackingUrl(), Instant.now());
        history.record(order.getId(), OrderStatus.SHIPPED, admin.id(), adminName(admin),
                request.courier() + " " + request.trackingNumber());
        orderEmailService.sendShipped(order);
        return detail(order);
    }

    @Transactional
    public AdminOrderDetail deliver(String orderNumber, AuthUser admin) {
        CustomerOrder order = lock(orderNumber);
        if (order.getStatus() != OrderStatus.SHIPPED) {
            throw new ConflictException("Only shipped orders can be marked delivered. This order is "
                    + order.getStatus() + ".");
        }
        order.markDelivered(Instant.now());
        history.record(order.getId(), OrderStatus.DELIVERED, admin.id(), adminName(admin), null);
        orderEmailService.sendDelivered(order);
        return detail(order);
    }

    // Unpaid: cancelled. Paid and not shipped: cancelled, the diamonds go back on sale and the full
    // payment is refunded automatically through Razorpay. Shipped orders go through a return instead.
    @Transactional
    public AdminOrderDetail cancel(String orderNumber, String reason, AuthUser admin) {
        if (reason == null || reason.isBlank()) {
            throw new com.keianluxandor.backend.common.BadRequestException("Please give a reason for cancelling.");
        }
        CustomerOrder order = lock(orderNumber);
        boolean wasPaid = order.getStatus() == OrderStatus.PAID;
        String name = adminName(admin);
        orderService.cancelByAdmin(order, reason.trim(), admin.id(), name);
        if (wasPaid) {
            UUID refundId = refundService.requestForOrder(order.getId(), null, Refund.Reason.ORDER_CANCELLED, null, name);
            refundService.sendAfterCommit(refundId);
        }
        orderEmailService.sendCancelledByShop(order, wasPaid);
        return detail(order);
    }

    @Transactional
    public AdminOrderDetail addNote(String orderNumber, String text, AuthUser admin) {
        if (text == null || text.isBlank()) {
            throw new com.keianluxandor.backend.common.BadRequestException("The note is empty.");
        }
        String trimmed = text.trim();
        if (trimmed.length() > 2000) {
            throw new com.keianluxandor.backend.common.BadRequestException("A note can be at most 2000 characters.");
        }
        CustomerOrder order = orderRepository.findByOrderNumber(normalize(orderNumber))
                .orElseThrow(() -> new NotFoundException("Order not found."));
        noteRepository.save(new OrderNote(order.getId(), admin.id(), adminName(admin), trimmed));
        return detail(order);
    }

    // Paid orders waiting to be shipped, oldest payment first
    @Transactional(readOnly = true)
    public List<PackingOrder> packingList() {
        List<CustomerOrder> orders = lockingOrderRepository.findByStatusOrderByPaidAtAsc(OrderStatus.PAID);
        List<UUID> productIds = orders.stream().flatMap(o -> o.getItems().stream())
                .map(OrderItem::getProductId).filter(java.util.Objects::nonNull).distinct().toList();
        Map<UUID, String> certificates = new java.util.HashMap<>();
        if (!productIds.isEmpty()) {
            jdbc.query("SELECT product_id, certificate_number FROM diamond_details WHERE product_id IN (:ids)",
                    new MapSqlParameterSource("ids", productIds),
                    rs -> { certificates.put(rs.getObject("product_id", UUID.class), rs.getString("certificate_number")); });
        }
        return orders.stream().map(o -> new PackingOrder(
                o.getOrderNumber(),
                o.getPaidAt(),
                new PackingOrder.ShipTo(o.getShippingAddress().fullName(), o.getShippingAddress().city(),
                        o.getShippingAddress().state(), o.getShippingAddress().pincode(),
                        o.getShippingAddress().country()),
                o.getItems().stream().map(i -> new PackingOrder.Item(i.getSku(), i.getProductName(),
                        i.getDescription(), i.getImageUrl(),
                        i.getProductId() == null ? null : certificates.get(i.getProductId()))).toList()))
                .toList();
    }

    // Summaries of one customer's orders (admin customer page)
    @Transactional(readOnly = true)
    public List<AdminOrderSummary> summariesForCustomer(UUID userId) {
        User user = userRepository.findById(userId).orElse(null);
        return lockingOrderRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(order -> new AdminOrderSummary(order.getOrderNumber(), order.getStatus(),
                        user == null ? null : user.getFullName(), user == null ? null : user.getEmail(),
                        order.getItems().size(),
                        order.getItems().isEmpty() ? null : order.getItems().get(0).getProductName(),
                        order.getTotalPaise(), order.getCreatedAt(), order.getPaidAt()))
                .toList();
    }

    private CustomerOrder lock(String orderNumber) {
        return lockingOrderRepository.findByOrderNumberForUpdate(normalize(orderNumber))
                .orElseThrow(() -> new NotFoundException("Order not found."));
    }

    private String adminName(AuthUser admin) {
        return userRepository.findById(admin.id()).map(User::getFullName).orElse(admin.email());
    }

    private static String normalize(String orderNumber) {
        return orderNumber.trim().toUpperCase(Locale.ROOT);
    }

    private AdminOrderDetail detail(CustomerOrder order) {
        AdminOrderDetail.Customer customer = userRepository.findById(order.getUserId())
                .map(user -> new AdminOrderDetail.Customer(
                        user.getId(), user.getFullName(), user.getEmail(), user.getPhone()))
                .orElse(null);

        List<OrderItemResponse> items = order.getItems().stream().map(OrderItemResponse::from).toList();

        List<Payment> attempts = paymentRepository.findByOrderIdOrderByAttemptNumberAsc(order.getId());
        List<AdminOrderDetail.PaymentAttempt> payments = attempts.stream()
                .map(p -> new AdminOrderDetail.PaymentAttempt(
                        p.getAttemptNumber(),
                        p.getProviderOrderId(),
                        p.getProviderPaymentId(),
                        p.getAmountPaise(),
                        p.getStatus(),
                        p.getFailureReason(),
                        p.getCreatedAt()))
                .toList();

        AdminOrderDetail.Payment payment = attempts.stream()
                .filter(p -> p.getStatus() == PaymentStatus.PAID || p.getStatus() == PaymentStatus.REFUNDED)
                .filter(p -> p.getProviderPaymentId() != null)
                .findFirst()
                .map(p -> new AdminOrderDetail.Payment(p.getProviderOrderId(), p.getProviderPaymentId(), null,
                        order.getPaidAt()))
                .orElse(null);

        List<AdminOrderDetail.RefundLine> refunds = refundService.forOrder(order.getId()).stream()
                .map(r -> new AdminOrderDetail.RefundLine(r.getId(), r.getAmountPaise(), r.getCurrency(),
                        r.getStatus(), r.getReason(), r.getProviderRefundId(), r.getLastError(),
                        r.getRequestedBy(), r.getCreatedAt()))
                .toList();

        List<AdminOrderDetail.HistoryEntry> historyLines = history.of(order).stream()
                .map(e -> new AdminOrderDetail.HistoryEntry(e.status(), e.at(), e.by(), e.note()))
                .toList();

        List<AdminOrderDetail.Note> notes = noteRepository.findByOrderIdOrderByCreatedAtAsc(order.getId()).stream()
                .map(n -> new AdminOrderDetail.Note(n.getCreatedAt(), n.getAuthorName(), n.getText()))
                .toList();

        return new AdminOrderDetail(
                order.getOrderNumber(),
                order.getStatus(),
                customer,
                order.getSubtotalPaise(),
                order.getShippingPaise(),
                order.getDiscountPaise(),
                order.getGstPaise(),
                order.getTotalPaise(),
                order.getCurrency(),
                order.getCouponCode(),
                order.getShippingAddress(),
                items,
                payment,
                payments,
                refunds,
                ShipmentResponse.of(order),
                returnSummaries.latestFor(order.getId()),
                historyLines,
                notes,
                order.getCreatedAt(),
                order.getExpiresAt(),
                order.getPaidAt(),
                order.getCancelledAt(),
                order.getCancelReason());
    }

    @Transactional(readOnly = true)
    public AdminOrderStats stats() {
        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values()) {
            counts.put(status, 0L);
        }
        for (Object[] row : orderRepository.countOrdersPerStatus()) {
            counts.put((OrderStatus) row[0], ((Number) row[1]).longValue());
        }
        return new AdminOrderStats(counts, paymentRepository.countByStatus(PaymentStatus.REFUND_REQUIRED));
    }

    // Builds the WHERE part from the filters that were given
    private static Specification<CustomerOrder> filter(OrderStatus status, String q, LocalDate from, LocalDate to) {
        return (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();

            if (status != null) {
                conditions.add(cb.equal(root.get("status"), status));
            }
            if (from != null) {
                Instant start = from.atStartOfDay(INDIA).toInstant();
                conditions.add(cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), start));
            }
            if (to != null) {
                Instant endExclusive = to.plusDays(1).atStartOfDay(INDIA).toInstant();
                conditions.add(cb.lessThan(root.<Instant>get("createdAt"), endExclusive));
            }
            if (q != null && !q.isBlank()) {
                String text = q.trim();
                if (text.length() > 100) {
                    text = text.substring(0, 100);
                }
                if (text.toUpperCase(Locale.ROOT).matches("KL\\d+")) {
                    // Looks like an order number: exact match
                    conditions.add(cb.equal(root.get("orderNumber"), text.toUpperCase(Locale.ROOT)));
                } else {
                    // Otherwise: orders of customers whose email contains the text
                    Subquery<UUID> matchingUsers = query.subquery(UUID.class);
                    Root<User> user = matchingUsers.from(User.class);
                    matchingUsers.select(user.<UUID>get("id"))
                            .where(cb.like(cb.lower(user.get("email")),
                                    "%" + escapeLike(text.toLowerCase(Locale.ROOT)) + "%", '\\'));
                    conditions.add(root.get("userId").in(matchingUsers));
                }
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    // So that % and _ typed by the admin are searched as normal characters
    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}