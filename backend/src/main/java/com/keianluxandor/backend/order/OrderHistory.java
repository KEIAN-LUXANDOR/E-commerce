package com.keianluxandor.backend.order;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

// Writes and reads the status history of orders (table order_events).
// Orders placed before V20 have no events: their history is rebuilt from the order's own dates.
@Component
public class OrderHistory {

    public static final String CUSTOMER = "Customer";
    public static final String SYSTEM = "System";
    public static final String RAZORPAY = "Razorpay";

    // One line of history. by = who did it ("Customer", "Razorpay", "System" or an admin's name).
    public record Entry(OrderStatus status, Instant at, String by, String note) {
    }

    private final OrderEventRepository repository;

    public OrderHistory(OrderEventRepository repository) {
        this.repository = repository;
    }

    // Call in the same transaction as the status change
    public void record(UUID orderId, OrderStatus status, UUID actorId, String actorName, String note) {
        repository.save(new OrderEvent(orderId, status, actorId, actorName, cut(note)));
    }

    public List<Entry> of(CustomerOrder order) {
        List<OrderEvent> events = repository.findByOrderIdOrderByCreatedAtAsc(order.getId());
        if (!events.isEmpty()) {
            return events.stream()
                    .map(e -> new Entry(e.getStatus(), e.getCreatedAt(), e.getActorName(), e.getNote()))
                    .toList();
        }
        // Older order: rebuild from its dates
        List<Entry> rebuilt = new ArrayList<>();
        rebuilt.add(new Entry(OrderStatus.PENDING_PAYMENT, order.getCreatedAt(), null, null));
        add(rebuilt, OrderStatus.PAID, order.getPaidAt(), null);
        add(rebuilt, OrderStatus.SHIPPED, order.getShippedAt(), null);
        add(rebuilt, OrderStatus.DELIVERED, order.getDeliveredAt(), null);
        add(rebuilt, OrderStatus.CANCELLED, order.getCancelledAt(), order.getCancelReason());
        add(rebuilt, OrderStatus.REFUNDED, order.getRefundedAt(), null);
        rebuilt.sort(Comparator.comparing(Entry::at));
        return rebuilt;
    }

    private static void add(List<Entry> list, OrderStatus status, Instant at, String note) {
        if (at != null) {
            list.add(new Entry(status, at, null, note));
        }
    }

    private static String cut(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        String text = note.trim();
        return text.length() <= 500 ? text : text.substring(0, 500);
    }
}
