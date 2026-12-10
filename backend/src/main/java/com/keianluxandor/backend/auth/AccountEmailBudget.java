package com.keianluxandor.backend.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

import org.springframework.stereotype.Component;

// Protects the email sender from sign-up spam: at most MAX_PER_HOUR verification and
// password-reset emails per hour in total. Order emails are not limited by this.
// Kept in memory: fine for one server; it resets when the backend restarts.
@Component
public class AccountEmailBudget {

    static final int MAX_PER_HOUR = 60;

    private final Deque<Instant> sent = new ArrayDeque<>();

    // true = this email may be sent (and is counted); false = the hourly budget is used up
    public synchronized boolean tryUse() {
        Instant now = Instant.now();
        Instant oneHourAgo = now.minus(Duration.ofHours(1));
        while (!sent.isEmpty() && sent.peekFirst().isBefore(oneHourAgo)) {
            sent.pollFirst();
        }
        if (sent.size() >= MAX_PER_HOUR) {
            return false;
        }
        sent.addLast(now);
        return true;
    }
}