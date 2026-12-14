package com.keianluxandor.backend.order;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import com.keianluxandor.backend.address.Address;
import com.keianluxandor.backend.address.AddressRepository;
import com.keianluxandor.backend.address.Countries;
import com.keianluxandor.backend.address.ShippingCountries;
import com.keianluxandor.backend.cart.CartLineResponse;
import com.keianluxandor.backend.cart.CartResponse;
import com.keianluxandor.backend.cart.CartService;
import com.keianluxandor.backend.catalog.DiamondResponse;
import com.keianluxandor.backend.catalog.ProductResponse;
import com.keianluxandor.backend.catalog.ProductVariantResponse;
import com.keianluxandor.backend.catalog.StockService;
import com.keianluxandor.backend.common.ConflictException;
import com.keianluxandor.backend.common.NotFoundException;
import com.keianluxandor.backend.common.PageResponse;
import com.keianluxandor.backend.coupon.CouponService;
import com.keianluxandor.backend.user.EmailVerificationGuard;

@Service
public class OrderService {

    // How long the customer has to pay before the diamonds go back on sale
    static final Duration PAYMENT_WINDOW = Duration.ofMinutes(15);

    private static final int MAX_PAGE_SIZE = 50;

    private final OrderRepository orderRepository;
    private final CartService cartService;
    private final StockService stockService;
    private final AddressRepository addressRepository;
    private final EmailVerificationGuard emailVerificationGuard;
    private final ShippingCountries shippingCountries;
    private final String storeCurrency;
    private final OrderHistory history;
    private final InvoiceIssuer invoiceIssuer;
    private final ReturnSummaryQuery returnSummaries;
    private final CouponService couponService;

    // Used to re-read an order after locking it (see confirmPayment)
    @PersistenceContext
    private EntityManager entityManager;

    public OrderService(OrderRepository orderRepository,
                        CartService cartService,
                        StockService stockService,
                        AddressRepository addressRepository,
                        EmailVerificationGuard emailVerificationGuard,
                        ShippingCountries shippingCountries,
                        @Value("${app.store.currency:USD}") String storeCurrency,
                        OrderHistory history,
                        InvoiceIssuer invoiceIssuer,
                        ReturnSummaryQuery returnSummaries,
                        CouponService couponService) {
        this.orderRepository = orderRepository;
        this.cartService = cartService;
        this.stockService = stockService;
        this.addressRepository = addressRepository;
        this.emailVerificationGuard = emailVerificationGuard;
        this.shippingCountries = shippingCountries;
        this.storeCurrency = storeCurrency;
        this.history = history;
        this.invoiceIssuer = invoiceIssuer;
        this.returnSummaries = returnSummaries;
        this.couponService = couponService;
    }

    // Creates an order from the cart and reserves the diamonds.
    // Everything happens in one transaction: if any step fails, nothing is saved or reserved.
    @Transactional
    public OrderResponse placeOrder(UUID userId, UUID addressId) {
        emailVerificationGuard.requireVerifiedEmail(userId);

        orderRepository.findFirstByUserIdAndStatus(userId, OrderStatus.PENDING_PAYMENT).ifPresent(pending -> {
            throw new ConflictException("You already have an unpaid order (" + pending.getOrderNumber()
                    + "). Please pay for it or cancel it first.");
        });

        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new NotFoundException("Address not found."));

        // The list of delivery countries may have changed since the address was saved
        if (!shippingCountries.isAllowed(address.getCountry())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sorry, we don't deliver to "
                    + Countries.name(address.getCountry()) + " yet. Please choose another address.");
        }

        CartResponse cart = cartService.getCart(userId);
        if (cart.items().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Your cart is empty.");
        }
        if (cart.hasUnavailableItems()) {
            throw new ConflictException(
                    "Some diamonds in your cart have been sold. Please remove them and try again.");
        }

        CustomerOrder order = new CustomerOrder(
                "KL" + orderRepository.nextOrderNumber(),
                userId,
                toShippingAddress(address),
                Instant.now().plus(PAYMENT_WINDOW),
                storeCurrency);

        for (CartLineResponse line : cart.items()) {
            ProductResponse product = line.product();

            // Reserve in the database. If someone else bought it a moment ago, the whole order is undone.
            if (!stockService.reserveOne(line.variantId())) {
                throw new ConflictException("Sorry, " + product.name()
                        + " has just been sold. Please remove it from your cart.");
            }

            order.addItem(
                    product.id(),
                    line.variantId(),
                    product.slug(),
                    product.name(),
                    skuOf(product, line.variantId()),
                    summaryOf(product.diamond()),
                    firstImageOf(product),
                    line.pricePaise());
        }

        // Coupon in the cart: checked again now (its usage limit may have been reached meanwhile)
        if (cart.couponId() != null && cart.discountPaise() > 0) {
            couponService.requireUsableForOrder(cart.couponId(), userId);
            order.applyCoupon(cart.couponId(), cart.coupon().code(), cart.discountPaise());
        }

        try {
            orderRepository.saveAndFlush(order);
        } catch (DataIntegrityViolationException e) {
            // Two "Place order" clicks at the same moment: the database allows only one unpaid order
            throw new ConflictException("You already have an unpaid order. Please pay for it or cancel it first.");
        }

        cart.items().forEach(line -> cartService.removeItem(userId, line.variantId()));
        couponService.removeFromCart(userId);
        history.record(order.getId(), OrderStatus.PENDING_PAYMENT, userId, OrderHistory.CUSTOMER, null);

        return OrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> listOrders(UUID userId, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Page<CustomerOrder> result = orderRepository.findByUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(safePage, safeSize));

        Map<UUID, ReturnSummaryResponse> returns = returnSummaries.latestFor(
                result.getContent().stream().map(CustomerOrder::getId).toList());

        return new PageResponse<>(
                result.getContent().stream().map(o -> OrderResponse.from(o, returns.get(o.getId()))).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID userId, String orderNumber) {
        return orderRepository.findByOrderNumberAndUserId(orderNumber, userId)
                .map(order -> OrderResponse.from(order, returnSummaries.latestFor(order.getId())))
                .orElseThrow(() -> new NotFoundException("Order not found."));
    }

    // Customer cancels an unpaid order: the diamonds go back on sale
    @Transactional
    public OrderResponse cancelOrder(UUID userId, String orderNumber) {
        CustomerOrder order = orderRepository.findByOrderNumberAndUserIdForUpdate(orderNumber, userId)
                .orElseThrow(() -> new NotFoundException("Order not found."));

        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new ConflictException("Only unpaid orders can be cancelled.");
        }

        cancelAndRelease(order, "CUSTOMER_CANCELLED", userId, OrderHistory.CUSTOMER);
        return OrderResponse.from(order);
    }

    // Used by the expiry job: cancels the order only if it is still unpaid and its time is up.
    // The row lock means a payment arriving at the same moment can't clash with this.
    @Transactional
    public boolean expireIfUnpaid(UUID orderId) {
        CustomerOrder order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null
                || order.getStatus() != OrderStatus.PENDING_PAYMENT
                || order.getExpiresAt().isAfter(Instant.now())) {
            return false;
        }
        cancelAndRelease(order, "PAYMENT_TIMEOUT", null, OrderHistory.SYSTEM);
        return true;
    }

    // Called when Razorpay confirms a payment for this order.
    // Locks the order row, so the expiry job or a second payment can't change it at the same moment.
    @Transactional
    public PaymentOutcome confirmPayment(UUID orderId) {
        CustomerOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Order not found."));

        // verifyPayment may have read this order earlier in the same transaction, before we waited
        // for the lock. Re-read it, so we see a payment another request has just saved.
        entityManager.refresh(order);

        Instant now = Instant.now();

        return switch (order.getStatus()) {
            case PENDING_PAYMENT -> {
                order.markPaid(now);
                afterPaid(order);
                yield PaymentOutcome.PAID;
            }
            case PAID, SHIPPED, DELIVERED -> PaymentOutcome.ALREADY_PAID;
            case CANCELLED -> {
                // Paid after the order expired or was cancelled: take the diamonds again if nobody bought them
                if (reserveAll(order)) {
                    order.reopenAsPaid(now);
                    afterPaid(order);
                    yield PaymentOutcome.PAID;
                }
                yield PaymentOutcome.NEEDS_REFUND;
            }
            case REFUNDED -> PaymentOutcome.NEEDS_REFUND;
        };
    }

    // History line and invoice number for an order that has just been paid
    private void afterPaid(CustomerOrder order) {
        history.record(order.getId(), OrderStatus.PAID, null, OrderHistory.RAZORPAY, null);
        invoiceIssuer.issueIfMissing(order.getId());
    }

    // Puts every diamond back on sale and marks an UNPAID order CANCELLED.
    void cancelAndRelease(CustomerOrder order, String reason, UUID actorId, String actorName) {
        releaseStock(order);
        order.cancel(reason, Instant.now());
        history.record(order.getId(), OrderStatus.CANCELLED, actorId, actorName, reason);
    }

    // Puts every diamond of the order back on sale (order cancelled, or a returned diamond received)
    public void releaseStock(CustomerOrder order) {
        order.getItems().stream()
                .map(OrderItem::getVariantId)
                .filter(Objects::nonNull)
                .forEach(stockService::releaseOne);
    }

    // Admin cancels an order. Unpaid: just cancelled. Paid (not shipped): cancelled, and the caller refunds it.
    // The order row must already be locked by the caller.
    @Transactional
    public void cancelByAdmin(CustomerOrder order, String reason, UUID adminId, String adminName) {
        switch (order.getStatus()) {
            case PENDING_PAYMENT -> cancelAndRelease(order, reason, adminId, adminName);
            case PAID -> {
                releaseStock(order);
                order.cancelPaid(reason, Instant.now());
                history.record(order.getId(), OrderStatus.CANCELLED, adminId, adminName, reason);
            }
            default -> throw new ConflictException("Only unpaid or paid (not yet shipped) orders can be cancelled.");
        }
    }

    // Reserves every diamond of the order again. If one is already gone, gives back the ones taken.
    private boolean reserveAll(CustomerOrder order) {
        List<UUID> taken = new ArrayList<>();
        for (OrderItem item : order.getItems()) {
            if (item.getVariantId() == null || !stockService.reserveOne(item.getVariantId())) {
                taken.forEach(stockService::releaseOne);
                return false;
            }
            taken.add(item.getVariantId());
        }
        return true;
    }

    // Copy of the address at the time of ordering (country included)
    private static ShippingAddress toShippingAddress(Address address) {
        return new ShippingAddress(
                address.getFullName(),
                address.getPhone(),
                address.getLine1(),
                address.getLine2(),
                address.getLandmark(),
                address.getCity(),
                address.getState(),
                address.getPincode(),
                address.getCountry());
    }

    private static String skuOf(ProductResponse product, UUID variantId) {
        return product.variants().stream()
                .filter(variant -> variant.id().equals(variantId))
                .map(ProductVariantResponse::sku)
                .findFirst()
                .orElse("UNKNOWN");
    }

    // e.g. "2.01 ct, F, VS1, IGI"
    private static String summaryOf(DiamondResponse diamond) {
        if (diamond == null) {
            return null;
        }
        return diamond.carat() + " ct, " + diamond.color() + ", " + diamond.clarity() + ", " + diamond.lab();
    }

    private static String firstImageOf(ProductResponse product) {
        return product.images().isEmpty() ? null : product.images().get(0).url();
    }
}