package com.keianluxandor.backend.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.keianluxandor.backend.address.AddressRepository;
import com.keianluxandor.backend.common.NotFoundException;
import com.keianluxandor.backend.common.PageResponse;
import com.keianluxandor.backend.user.Role;
import com.keianluxandor.backend.user.User;

@Service
public class AdminCustomerService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AdminUserRepository userRepository;
    private final AddressRepository addressRepository;
    private final AdminOrderService adminOrderService;
    private final NamedParameterJdbcTemplate jdbc;

    public AdminCustomerService(AdminUserRepository userRepository, AddressRepository addressRepository,
                                AdminOrderService adminOrderService, NamedParameterJdbcTemplate jdbc) {
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
        this.adminOrderService = adminOrderService;
        this.jdbc = jdbc;
    }

    // q matches name, email or phone. Newest customers first.
    @Transactional(readOnly = true)
    public PageResponse<AdminCustomerSummary> list(String q, int page, int size) {
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        Page<User> result = userRepository.findAll(customers(q), pageRequest);
        Map<UUID, long[]> totals = totals(result.getContent().stream().map(User::getId).toList());
        List<AdminCustomerSummary> rows = result.getContent().stream()
                .map(u -> summary(u, totals.getOrDefault(u.getId(), new long[2])))
                .toList();
        return new PageResponse<>(rows, result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AdminCustomer get(UUID id) {
        User user = userRepository.findById(id)
                .filter(u -> u.getRole() == Role.CUSTOMER)
                .orElseThrow(() -> new NotFoundException("Customer not found."));
        long[] total = totals(List.of(id)).getOrDefault(id, new long[2]);
        List<AdminCustomer.Address> addresses = addressRepository
                .findByUserIdOrderByDefaultAddressDescCreatedAtDesc(id).stream()
                .map(a -> new AdminCustomer.Address(a.getFullName(), a.getPhone(), a.getLine1(), a.getLine2(),
                        a.getLandmark(), a.getCity(), a.getState(), a.getPincode(), a.getCountry(),
                        a.isDefaultAddress()))
                .toList();
        return new AdminCustomer(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(),
                user.isEmailVerified(), user.getStatus().name(), user.getCreatedAt(), total[0], total[1],
                addresses, adminOrderService.summariesForCustomer(id));
    }

    private static AdminCustomerSummary summary(User u, long[] total) {
        return new AdminCustomerSummary(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(),
                u.isEmailVerified(), u.getStatus().name(), u.getCreatedAt(), total[0], total[1]);
    }

    // user id -> [paid order count, total spent]
    private Map<UUID, long[]> totals(List<UUID> userIds) {
        Map<UUID, long[]> result = new HashMap<>();
        if (userIds.isEmpty()) {
            return result;
        }
        jdbc.query("""
                SELECT user_id,
                       count(*) FILTER (WHERE paid_at IS NOT NULL) AS paid_orders,
                       COALESCE(sum(total_paise) FILTER (WHERE status IN ('PAID','SHIPPED','DELIVERED')), 0) AS spent
                FROM orders WHERE user_id IN (:ids) GROUP BY user_id
                """, new MapSqlParameterSource("ids", userIds),
                rs -> { result.put(rs.getObject("user_id", UUID.class),
                        new long[] { rs.getLong("paid_orders"), rs.getLong("spent") }); });
        return result;
    }

    private static Specification<User> customers(String q) {
        return (root, query, cb) -> {
            var isCustomer = cb.equal(root.get("role"), Role.CUSTOMER);
            if (q == null || q.isBlank()) {
                return isCustomer;
            }
            String text = q.trim().toLowerCase(Locale.ROOT);
            if (text.length() > 100) {
                text = text.substring(0, 100);
            }
            String like = "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            return cb.and(isCustomer, cb.or(
                    cb.like(cb.lower(root.get("fullName")), like, '\\'),
                    cb.like(cb.lower(root.get("email")), like, '\\'),
                    cb.like(cb.lower(root.get("phone")), like, '\\')));
        };
    }
}
