package com.keianluxandor.backend.newsletter;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.keianluxandor.backend.common.BadRequestException;
import com.keianluxandor.backend.common.CountingRateLimiter;
import com.keianluxandor.backend.mail.EmailService;

// Newsletter with double opt-in (expected under GDPR and UK GDPR):
// sign-up -> email with a confirmation link -> CONFIRMED. Every mail later must include the unsubscribe link.
// The sign-up answer is always the same, so nobody can find out whether an address is subscribed.
@Service
public class NewsletterService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final NewsletterSubscriberRepository repository;
    private final CountingRateLimiter rateLimiter;
    private final EmailService emailService;
    private final String frontendUrl;

    public NewsletterService(NewsletterSubscriberRepository repository, CountingRateLimiter rateLimiter,
                             EmailService emailService, @Value("${app.frontend-url}") String frontendUrl) {
        this.repository = repository;
        this.rateLimiter = rateLimiter;
        this.emailService = emailService;
        this.frontendUrl = frontendUrl;
    }

    @Transactional
    public void subscribe(String rawEmail, String clientIp) {
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        if (email.isEmpty() || email.length() > 255 || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new BadRequestException("Enter a valid email address.");
        }
        rateLimiter.require("newsletter-ip:" + clientIp, 10, Duration.ofHours(1),
                "Too many sign-ups from your network. Please try again later.");
        // At most one confirmation email per address per 10 minutes; extra requests are quietly accepted
        if (!rateLimiter.tryAcquire("newsletter:" + email, 1, Duration.ofMinutes(10))) {
            return;
        }

        String token = newToken();
        NewsletterSubscriber subscriber = repository.findByEmailIgnoreCase(email).orElse(null);
        if (subscriber == null) {
            try {
                repository.saveAndFlush(new NewsletterSubscriber(email, sha256(token), newToken()));
            } catch (DataIntegrityViolationException e) {
                return;   // signed up at the same moment from another tab
            }
        } else if (subscriber.getStatus() == NewsletterSubscriber.Status.CONFIRMED) {
            return;       // already subscribed: nothing to send
        } else {
            subscriber.restart(sha256(token));
        }
        sendConfirmation(email, token);
    }

    // The link in the confirmation email. true = confirmed.
    @Transactional
    public boolean confirm(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        return repository.findByConfirmTokenHash(sha256(token.trim())).map(s -> {
            s.confirm();
            return true;
        }).orElse(false);
    }

    // The link at the bottom of every newsletter. true = unsubscribed (or already was).
    @Transactional
    public boolean unsubscribe(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        return repository.findByUnsubscribeToken(token.trim()).map(s -> {
            s.unsubscribe();
            return true;
        }).orElse(false);
    }

    private void sendConfirmation(String email, String token) {
        // Through the website's /api address, which forwards to this backend
        String link = frontendUrl + "/api/newsletter/confirm?token=" + token;
        String text = "Hello,\n\nPlease confirm that you want to receive the Keian Luxandor newsletter "
                + "(new diamonds and offers, about twice a month):\n\n" + link + "\n\n"
                + "If you didn't sign up, ignore this email and you won't hear from us.\n\nKeian Luxandor";
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                emailService.send(email, "Please confirm your newsletter subscription", text);
            }
        });
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
