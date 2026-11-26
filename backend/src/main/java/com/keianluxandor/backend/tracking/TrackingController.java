package com.keianluxandor.backend.tracking;

import java.time.Duration;
import java.util.Locale;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.keianluxandor.backend.common.CountingRateLimiter;
import com.keianluxandor.backend.common.NotFoundException;
import com.keianluxandor.backend.order.CustomerOrder;
import com.keianluxandor.backend.order.OrderHistory;
import com.keianluxandor.backend.order.OrderRepository;
import com.keianluxandor.backend.order.ShipmentResponse;
import com.keianluxandor.backend.user.UserRepository;

// Public "track your order": order number + the email used for the order.
// The same "not found" answer whether the number or the email is wrong, so numbers can't be guessed,
// and at most 20 tries per hour from one address.
@RestController
public class TrackingController {

    public record TrackRequest(String orderNumber, String email) {
    }

    private static final String NOT_FOUND = "We couldn't find an order with this number and email.";

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final OrderHistory history;
    private final CountingRateLimiter rateLimiter;

    public TrackingController(OrderRepository orderRepository, UserRepository userRepository, OrderHistory history,
                              CountingRateLimiter rateLimiter) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.history = history;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/api/v1/orders/track")
    @Transactional(readOnly = true)
    public TrackingResponse track(@RequestBody TrackRequest request, jakarta.servlet.http.HttpServletRequest http) {
        rateLimiter.require("track:" + CountingRateLimiter.clientIp(http), 20, Duration.ofHours(1),
                "Too many tracking requests. Please try again in a while.");
        if (request == null || request.orderNumber() == null || request.email() == null) {
            throw new NotFoundException(NOT_FOUND);
        }
        String number = request.orderNumber().trim().toUpperCase(Locale.ROOT);
        String email = request.email().trim();

        CustomerOrder order = orderRepository.findByOrderNumber(number)
                .filter(o -> userRepository.findById(o.getUserId())
                        .map(u -> u.getEmail().equalsIgnoreCase(email)).orElse(false))
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));

        return new TrackingResponse(
                order.getOrderNumber(),
                order.getStatus(),
                order.getCreatedAt(),
                new TrackingResponse.DeliverTo(order.getShippingAddress().city(), order.getShippingAddress().pincode(),
                        order.getShippingAddress().country()),
                ShipmentResponse.of(order),
                history.of(order).stream().map(e -> new TrackingResponse.Step(e.status(), e.at())).toList());
    }
}
