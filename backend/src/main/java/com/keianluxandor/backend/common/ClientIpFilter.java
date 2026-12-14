package com.keianluxandor.backend.common;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ClientIpFilter extends OncePerRequestFilter {

    static final String RATE_LIMIT_KEY_ATTRIBUTE = ClientIpFilter.class.getName() + ".rateLimitKey";
    static final String CLIENT_IP_HEADER = "X-KL-Client-IP";
    static final String SECRET_HEADER = "X-KL-Proxy-Secret";
    private static final byte[] FALLBACK_HMAC_KEY = "keian-client-ip-rate-limit".getBytes(StandardCharsets.UTF_8);

    private final byte[] secret;

    public ClientIpFilter(@Value("${app.client-ip.forward-secret:}") String secret) {
        String trimmed = secret == null ? "" : secret.trim();
        this.secret = trimmed.isEmpty() ? null : trimmed.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String ip = resolve(request);
        request.setAttribute(RATE_LIMIT_KEY_ATTRIBUTE, fingerprint(ip, secret));
        chain.doFilter(request, response);
    }

    String resolve(HttpServletRequest request) {
        if (secret != null) {
            String given = request.getHeader(SECRET_HEADER);
            String ip = request.getHeader(CLIENT_IP_HEADER);
            if (given != null && ip != null
                    && MessageDigest.isEqual(secret, given.trim().getBytes(StandardCharsets.UTF_8))
                    && isValidIp(ip.trim())) {
                return ip.trim();
            }
        }
        String remote = request.getRemoteAddr();
        return remote == null ? "unknown" : remote;
    }

    static String fingerprint(String ip, byte[] key) {
        byte[] hmacKey = key == null ? FALLBACK_HMAC_KEY : key;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(ip.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Unable to create the IP rate-limit fingerprint.", error);
        }
    }

    static boolean isValidIp(String address) {
        if (address == null || address.length() < 2 || address.length() > 45) return false;
        return address.indexOf(':') >= 0 ? isValidIpv6(address) : isValidIpv4(address);
    }

    private static boolean isValidIpv4(String address) {
        String[] octets = address.split("\\.", -1);
        if (octets.length != 4) return false;

        for (String octet : octets) {
            if (octet.isEmpty() || octet.length() > 3 || (octet.length() > 1 && octet.charAt(0) == '0')) {
                return false;
            }
            int value = 0;
            for (int i = 0; i < octet.length(); i++) {
                char digit = octet.charAt(i);
                if (digit < '0' || digit > '9') return false;
                value = value * 10 + digit - '0';
            }
            if (value > 255) return false;
        }
        return true;
    }

    private static boolean isValidIpv6(String address) {
        if (address.indexOf('%') >= 0) return false;

        String normalized = address;
        if (address.indexOf('.') >= 0) {
            int lastColon = address.lastIndexOf(':');
            if (lastColon < 0 || !isValidIpv4(address.substring(lastColon + 1))) return false;
            normalized = address.substring(0, lastColon + 1) + "0:0";
        }

        int compression = normalized.indexOf("::");
        if (compression != normalized.lastIndexOf("::")) return false;

        String[] sides = compression < 0
                ? new String[] { normalized }
                : new String[] { normalized.substring(0, compression), normalized.substring(compression + 2) };
        List<String> groups = new ArrayList<>();
        for (String side : sides) {
            if (side.isEmpty()) continue;
            for (String group : side.split(":", -1)) {
                if (group.isEmpty()) return false;
                groups.add(group);
            }
        }

        if (compression < 0 ? groups.size() != 8 : groups.size() >= 8) return false;
        for (String group : groups) {
            if (group.length() > 4) return false;
            for (int i = 0; i < group.length(); i++) {
                char digit = group.charAt(i);
                if (!((digit >= '0' && digit <= '9')
                        || (digit >= 'a' && digit <= 'f')
                        || (digit >= 'A' && digit <= 'F'))) return false;
            }
        }
        return true;
    }
}
