package com.keianluxandor.backend.coupon;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.keianluxandor.backend.common.BadRequestException;
import com.keianluxandor.backend.common.ConflictException;
import com.keianluxandor.backend.common.NotFoundException;

// Coupons: admin management, applying one to a cart, and the checks done again when the order is placed.
// Rules:
//  - a coupon is "used" once an order with it is PAID (or later shipped/delivered);
//  - unpaid orders hold a use while they wait for payment, so the limit can't be exceeded;
//  - each customer can use a coupon once;
//  - at least 1.00 is always left to pay (Razorpay's minimum).
@Service
public class CouponService {

    private static final long MIN_TO_PAY = 100;
    private static final String USED_STATUSES = "('PAID','SHIPPED','DELIVERED')";

    private final CouponRepository couponRepository;
    private final JdbcTemplate jdbc;

    public CouponService(CouponRepository couponRepository, JdbcTemplate jdbc) {
        this.couponRepository = couponRepository;
        this.jdbc = jdbc;
    }

    // ---------- admin ----------

    @Transactional(readOnly = true)
    public List<CouponResponse> list() {
        Map<UUID, Long> used = usedCounts();
        return couponRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(c -> CouponResponse.from(c, used.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Transactional
    public CouponResponse create(CouponRequest request) {
        validate(request);
        if (couponRepository.existsByCode(request.code())) {
            throw new ConflictException("A coupon with this code already exists.");
        }
        Coupon saved = couponRepository.save(new Coupon(request));
        return CouponResponse.from(saved, 0);
    }

    @Transactional
    public CouponResponse update(UUID id, CouponRequest request) {
        validate(request);
        Coupon coupon = couponRepository.findById(id).orElseThrow(() -> new NotFoundException("Coupon not found."));
        if (couponRepository.existsByCodeAndIdNot(request.code(), id)) {
            throw new ConflictException("A coupon with this code already exists.");
        }
        coupon.apply(request);
        return CouponResponse.from(coupon, usedCount(id));
    }

    // Orders keep the code they used, so deleting a coupon never changes an order
    @Transactional
    public void delete(UUID id) {
        if (!couponRepository.existsById(id)) {
            throw new NotFoundException("Coupon not found.");
        }
        couponRepository.deleteById(id);
    }

    // ---------- cart ----------

    // Applies a code to the customer's cart. subtotalPaise = the cart's current subtotal.
    @Transactional
    public void applyToCart(UUID userId, String rawCode, long subtotalPaise) {
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase(Locale.ROOT);
        if (code.isEmpty()) {
            throw new BadRequestException("Please enter a coupon code.");
        }
        Coupon coupon = couponRepository.findByCode(code)
                .orElseThrow(() -> new BadRequestException("This coupon code is not valid."));
        String problem = problemWith(coupon, userId, subtotalPaise, false);
        if (problem != null) {
            throw new BadRequestException(problem);
        }
        jdbc.update("""
                INSERT INTO cart_coupons (user_id, coupon_id, applied_at) VALUES (?, ?, now())
                ON CONFLICT (user_id) DO UPDATE SET coupon_id = EXCLUDED.coupon_id, applied_at = now()
                """, userId, coupon.getId());
    }

    @Transactional
    public void removeFromCart(UUID userId) {
        jdbc.update("DELETE FROM cart_coupons WHERE user_id = ?", userId);
    }

    // The coupon in the cart and its discount, or null when there is none or it is no longer valid
    @Transactional(readOnly = true)
    public AppliedCoupon priceCart(UUID userId, long subtotalPaise) {
        List<UUID> ids = jdbc.queryForList("SELECT coupon_id FROM cart_coupons WHERE user_id = ?", UUID.class, userId);
        if (ids.isEmpty() || subtotalPaise <= 0) {
            return null;
        }
        Coupon coupon = couponRepository.findById(ids.get(0)).orElse(null);
        if (coupon == null || problemWith(coupon, userId, subtotalPaise, false) != null) {
            return null;
        }
        long discount = Math.min(coupon.discountFor(subtotalPaise), Math.max(0, subtotalPaise - MIN_TO_PAY));
        if (discount <= 0) {
            return null;
        }
        return new AppliedCoupon(coupon.getId(), coupon.getCode(), coupon.getDescription(), discount);
    }

    // Placing the order: checked again inside the order's transaction.
    // Locks the coupon row, so two customers can't take the last use at the same moment.
    @Transactional
    public void requireUsableForOrder(UUID couponId, UUID userId) {
        jdbc.queryForList("SELECT id FROM coupons WHERE id = ? FOR UPDATE", UUID.class, couponId);
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ConflictException("The coupon in your cart no longer exists. Please remove it."));
        String problem = problemWith(coupon, userId, Long.MAX_VALUE, true);
        if (problem != null) {
            throw new ConflictException(problem + " Please remove it from your cart.");
        }
    }

    // null = fine; otherwise the reason, as shown to the customer
    private String problemWith(Coupon coupon, UUID userId, long subtotalPaise, boolean countPending) {
        if (!coupon.isLiveAt(Instant.now())) {
            return "This coupon has expired or is not active.";
        }
        if (subtotalPaise < coupon.getMinOrderPaise()) {
            return "This coupon needs a minimum order of " + major(coupon.getMinOrderPaise()) + ".";
        }
        if (coupon.getUsageLimit() != null) {
            long taken = countPending ? usedOrHeldCount(coupon.getId()) : usedCount(coupon.getId());
            if (taken >= coupon.getUsageLimit()) {
                return "This coupon has been fully used.";
            }
        }
        Long mine = jdbc.queryForObject("SELECT count(*) FROM orders WHERE coupon_id = ? AND user_id = ? AND status IN "
                + USED_STATUSES, Long.class, coupon.getId(), userId);
        if (mine != null && mine > 0) {
            return "You have already used this coupon.";
        }
        return null;
    }

    private long usedCount(UUID couponId) {
        Long n = jdbc.queryForObject("SELECT count(*) FROM orders WHERE coupon_id = ? AND status IN " + USED_STATUSES,
                Long.class, couponId);
        return n == null ? 0 : n;
    }

    private long usedOrHeldCount(UUID couponId) {
        Long n = jdbc.queryForObject("SELECT count(*) FROM orders WHERE coupon_id = ? AND status IN "
                + "('PENDING_PAYMENT','PAID','SHIPPED','DELIVERED')", Long.class, couponId);
        return n == null ? 0 : n;
    }

    private Map<UUID, Long> usedCounts() {
        return jdbc.query("SELECT coupon_id, count(*) AS n FROM orders WHERE coupon_id IS NOT NULL AND status IN "
                        + USED_STATUSES + " GROUP BY coupon_id",
                (rs, i) -> Map.entry(rs.getObject("coupon_id", UUID.class), rs.getLong("n")))
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private static void validate(CouponRequest r) {
        if (r.type() == Coupon.Type.PERCENT && (r.value() < 1 || r.value() > 100)) {
            throw new BadRequestException("A percentage coupon must be between 1 and 100.");
        }
        if (r.type() == Coupon.Type.FLAT && r.maxDiscountPaise() != null) {
            throw new BadRequestException("Maximum discount is only for percentage coupons.");
        }
        if (r.endsAt() != null && !r.endsAt().isAfter(r.startsAt())) {
            throw new BadRequestException("The end date must be after the start date.");
        }
    }

    // 250000 -> "2,500.00" (store currency, shown without a symbol)
    private static String major(long minor) {
        return String.format(Locale.US, "%,.2f", minor / 100.0);
    }
}
