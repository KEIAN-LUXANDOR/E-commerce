package com.keianluxandor.backend.common;

import java.time.Duration;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;

// "At most N requests per time window" for public forms (order tracking, enquiries, newsletter).
// Stored in the database (table request_counters), so it survives restarts and works with several servers.
@Component
public class CountingRateLimiter {

    private final JdbcTemplate jdbc;

    public CountingRateLimiter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // true = allowed (and counted); false = the limit for this window is used up.
    // One SQL statement, so two requests at the same moment are both counted.
    public boolean tryAcquire(String key, int maxHits, Duration window) {
        long seconds = window.toSeconds();
        Integer hits = jdbc.queryForObject("""
                INSERT INTO request_counters (counter_key, window_start, hits) VALUES (?, now(), 1)
                ON CONFLICT (counter_key) DO UPDATE SET
                    hits = CASE WHEN request_counters.window_start < now() - make_interval(secs => ?)
                                THEN 1 ELSE request_counters.hits + 1 END,
                    window_start = CASE WHEN request_counters.window_start < now() - make_interval(secs => ?)
                                THEN now() ELSE request_counters.window_start END
                RETURNING hits
                """, Integer.class, cut(key), seconds, seconds);
        return hits != null && hits <= maxHits;
    }

    // Same, throwing 429 with the given message when the limit is used up
    public void require(String key, int maxHits, Duration window, String message) {
        if (!tryAcquire(key, maxHits, window)) {
            throw new TooManyRequestsException(message);
        }
    }

    // Opaque per-address key for IP-based limits; plaintext addresses are never stored in counter keys.
    public static String clientIp(HttpServletRequest request) {
        Object key = request.getAttribute(ClientIpFilter.RATE_LIMIT_KEY_ATTRIBUTE);
        if (key instanceof String fingerprint && !fingerprint.isBlank()) {
            return fingerprint;
        }
        String ip = request.getRemoteAddr();
        return ClientIpFilter.fingerprint(ip == null ? "unknown" : ip, null);
    }

    // Once an hour, delete counters older than a day so the table stays small
    @Scheduled(fixedDelay = 3_600_000, initialDelay = 600_000)
    public void cleanUp() {
        jdbc.update("DELETE FROM request_counters WHERE window_start < now() - interval '1 day'");
    }

    private static String cut(String key) {
        return key.length() <= 320 ? key : key.substring(0, 320);
    }
}
