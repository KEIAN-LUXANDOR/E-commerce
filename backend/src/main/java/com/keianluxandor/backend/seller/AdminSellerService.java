package com.keianluxandor.backend.seller;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.keianluxandor.backend.common.ConflictException;
import com.keianluxandor.backend.common.NotFoundException;
import com.keianluxandor.backend.common.PageResponse;
import com.keianluxandor.backend.user.User;
import com.keianluxandor.backend.user.UserRepository;

// Admin side of seller applications: list, view, approve, reject, suspend
@Service
public class AdminSellerService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String NOT_FOUND = "Seller not found.";

    private final SellerProfileRepository sellerProfileRepository;
    private final UserRepository userRepository;
    private final SellerEmailService sellerEmails;

    public AdminSellerService(SellerProfileRepository sellerProfileRepository,
                              UserRepository userRepository,
                              SellerEmailService sellerEmails) {
        this.sellerProfileRepository = sellerProfileRepository;
        this.userRepository = userRepository;
        this.sellerEmails = sellerEmails;
    }

    // status = null means all statuses; q searches email and business name
    @Transactional(readOnly = true)
    public PageResponse<SellerResponse> list(SellerStatus status, String q, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(safePage, safeSize);

        // % and _ are removed so a search can't turn into a wildcard
        String search = (q == null || q.isBlank())
                ? ""
                : "%" + q.trim().toLowerCase(Locale.ROOT).replaceAll("[%_\\\\]", "") + "%";

        Page<SellerProfile> result = (status == null)
                ? sellerProfileRepository.search(search, pageable)
                : sellerProfileRepository.searchByStatus(status, search, pageable);

        List<UUID> ids = result.getContent().stream().map(SellerProfile::getUserId).toList();
        Map<UUID, User> users = userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<SellerResponse> items = result.getContent().stream()
                .filter(p -> users.containsKey(p.getUserId()))
                .map(p -> SellerResponse.from(users.get(p.getUserId()), p))
                .toList();

        return new PageResponse<>(items, safePage, safeSize, result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public SellerResponse get(UUID sellerId) {
        SellerProfile profile = sellerProfileRepository.findById(sellerId)
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));
        return SellerResponse.from(userOf(sellerId), profile);
    }

    // PENDING, REJECTED or SUSPENDED -> APPROVED. The seller must have verified their email.
    @Transactional
    public SellerResponse approve(UUID sellerId, UUID adminId, String note) {
        SellerProfile profile = lock(sellerId);
        User seller = userOf(sellerId);

        if (profile.getStatus() == SellerStatus.APPROVED) {
            throw new ConflictException("This seller is already approved.");
        }
        if (!seller.isEmailVerified()) {
            throw new ConflictException("The seller has not verified their email address yet.");
        }

        profile.review(SellerStatus.APPROVED, adminId, note);
        sellerEmails.approved(seller);
        return SellerResponse.from(seller, profile);
    }

    // PENDING -> REJECTED, with a reason the seller will see
    @Transactional
    public SellerResponse reject(UUID sellerId, UUID adminId, String reason) {
        requireReason(reason, "reject");
        SellerProfile profile = lock(sellerId);
        User seller = userOf(sellerId);

        if (profile.getStatus() != SellerStatus.PENDING) {
            throw new ConflictException("Only pending applications can be rejected. This one is "
                    + profile.getStatus() + ".");
        }

        profile.review(SellerStatus.REJECTED, adminId, reason);
        sellerEmails.rejected(seller, reason);
        return SellerResponse.from(seller, profile);
    }

    // APPROVED -> SUSPENDED. The seller is blocked on their next request (status is checked every time).
    @Transactional
    public SellerResponse suspend(UUID sellerId, UUID adminId, String reason) {
        requireReason(reason, "suspend");
        SellerProfile profile = lock(sellerId);
        User seller = userOf(sellerId);

        if (profile.getStatus() != SellerStatus.APPROVED) {
            throw new ConflictException("Only approved sellers can be suspended. This one is "
                    + profile.getStatus() + ".");
        }

        profile.review(SellerStatus.SUSPENDED, adminId, reason);
        sellerEmails.suspended(seller, reason);
        return SellerResponse.from(seller, profile);
    }

    private SellerProfile lock(UUID sellerId) {
        return sellerProfileRepository.findByIdForUpdate(sellerId)
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));
    }

    private User userOf(UUID sellerId) {
        return userRepository.findById(sellerId)
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));
    }

    private static void requireReason(String reason, String action) {
        if (reason == null || reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Please give a reason (\"note\") to " + action + " a seller. The seller will see it.");
        }
    }
}