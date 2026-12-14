package com.keianluxandor.backend.enquiry;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.keianluxandor.backend.common.BadRequestException;
import com.keianluxandor.backend.common.CountingRateLimiter;
import com.keianluxandor.backend.common.NotFoundException;
import com.keianluxandor.backend.common.PageResponse;
import com.keianluxandor.backend.mail.EmailService;

import jakarta.persistence.criteria.Predicate;

@Service
public class EnquiryService {

    private static final Logger log = LoggerFactory.getLogger(EnquiryService.class);
    private static final int MAX_PAGE_SIZE = 100;

    private final EnquiryRepository repository;
    private final CountingRateLimiter rateLimiter;
    private final EmailService emailService;
    private final String notifyEmail;

    public EnquiryService(EnquiryRepository repository, CountingRateLimiter rateLimiter, EmailService emailService,
                          @Value("${app.notifications.email:}") String notifyEmail) {
        this.repository = repository;
        this.rateLimiter = rateLimiter;
        this.emailService = emailService;
        this.notifyEmail = notifyEmail.trim();
    }

    @Transactional
    public void submit(EnquiryRequest request, UUID userId, String clientIp) {
        if (request.type() == Enquiry.Type.VIEWING && request.preferredDate() != null
                && request.preferredDate().isBefore(LocalDate.now())) {
            throw new BadRequestException("Please choose a date from today onwards.");
        }
        // Spam protection: 3 per email per 10 minutes, 10 per address per hour
        rateLimiter.require("enquiry:" + request.email(), 3, Duration.ofMinutes(10),
                "You have just sent us a few requests. Please wait a few minutes.");
        rateLimiter.require("enquiry-ip:" + clientIp, 10, Duration.ofHours(1),
                "Too many requests from your network. Please try again later.");

        Enquiry saved = repository.save(new Enquiry(userId, request));
        log.info("Enquiry {} ({}) received", saved.getId(), saved.getType());   // the message is never logged
        notifyShop(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<EnquiryResponse> list(Enquiry.Status status, Enquiry.Type type, int page, int size) {
        Specification<Enquiry> filter = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (status != null) {
                conditions.add(cb.equal(root.get("status"), status));
            }
            if (type != null) {
                conditions.add(cb.equal(root.get("type"), type));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
        Page<Enquiry> result = repository.findAll(filter, PageRequest.of(Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE), Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResponse<>(result.getContent().stream().map(EnquiryResponse::from).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional
    public EnquiryResponse setStatus(UUID id, Enquiry.Status status) {
        if (status == null) {
            throw new BadRequestException("Status is required.");
        }
        Enquiry enquiry = repository.findById(id).orElseThrow(() -> new NotFoundException("Enquiry not found."));
        enquiry.changeStatus(status);
        return EnquiryResponse.from(enquiry);
    }

    // Optional: email the shop about each new request (set app.notifications.email)
    private void notifyShop(Enquiry e) {
        if (notifyEmail.isBlank()) {
            return;
        }
        String subject = switch (e.getType()) {
            case VIEWING -> "New viewing request from " + e.getFullName();
            case DIAMOND_QUESTION -> "New question about a diamond from " + e.getFullName();
            case CONTACT -> "New enquiry from " + e.getFullName();
        };
        String body = "Type: " + e.getType() + "\nName: " + e.getFullName() + "\nEmail: " + e.getEmail()
                + "\nPhone: " + e.getPhone()
                + (e.getProductSlug() == null ? "" : "\nDiamond: " + e.getProductSlug())
                + (e.getPreferredDate() == null ? "" : "\nPreferred date: " + e.getPreferredDate()
                        + (e.getPreferredTime() == null ? "" : " (" + e.getPreferredTime() + ")"))
                + "\n\n" + e.getMessage() + "\n\nOpen the admin dashboard to reply.";
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                emailService.send(notifyEmail, subject, body);
            }
        });
    }
}
