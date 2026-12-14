package com.keianluxandor.backend.common;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ClientIpFilterTest {

    private static MockHttpServletRequest request(String secret, String clientIp) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/enquiries");
        request.setRemoteAddr("127.0.0.1");
        if (secret != null) {
            request.addHeader(ClientIpFilter.SECRET_HEADER, secret);
        }
        if (clientIp != null) {
            request.addHeader(ClientIpFilter.CLIENT_IP_HEADER, clientIp);
        }
        return request;
    }

    private static String keySeenByRateLimiter(ClientIpFilter filter, MockHttpServletRequest request) throws Exception {
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        return CountingRateLimiter.clientIp(request);
    }

    @Test
    void usesAStableHmacFingerprintForAValidForwardedAddress() throws Exception {
        ClientIpFilter filter = new ClientIpFilter("s3cret-value");
        String first = keySeenByRateLimiter(filter, request("s3cret-value", "203.0.113.7"));
        String second = keySeenByRateLimiter(filter, request("s3cret-value", "203.0.113.7"));

        assertThat(first).matches("[0-9a-f]{64}").isNotEqualTo("203.0.113.7");
        assertThat(second).isEqualTo(first);
        assertThat(keySeenByRateLimiter(filter, request("s3cret-value", "2001:db8::1"))).isNotEqualTo(first);
    }

    @Test
    void ignoresTheForwardedAddressWithAWrongOrMissingSecret() throws Exception {
        ClientIpFilter filter = new ClientIpFilter("s3cret-value");
        String fallback = ClientIpFilter.fingerprint(
                "127.0.0.1", "s3cret-value".getBytes(StandardCharsets.UTF_8));

        assertThat(keySeenByRateLimiter(filter, request("guess", "203.0.113.7"))).isEqualTo(fallback);
        assertThat(keySeenByRateLimiter(filter, request(null, "203.0.113.7"))).isEqualTo(fallback);
    }

    @Test
    void ignoresSomethingThatIsNotAnAddress() throws Exception {
        ClientIpFilter filter = new ClientIpFilter("s3cret-value");
        String fallback = ClientIpFilter.fingerprint(
                "127.0.0.1", "s3cret-value".getBytes(StandardCharsets.UTF_8));

        assertThat(keySeenByRateLimiter(filter, request("s3cret-value", "1.2.3.4, 5.6.7.8"))).isEqualTo(fallback);
        assertThat(keySeenByRateLimiter(filter, request("s3cret-value", "<script>"))).isEqualTo(fallback);
    }

    @Test
    void isSwitchedOffWhenNoSecretIsConfigured() throws Exception {
        ClientIpFilter filter = new ClientIpFilter("");

        assertThat(keySeenByRateLimiter(filter, request("", "203.0.113.7")))
                .isEqualTo(ClientIpFilter.fingerprint("127.0.0.1", null));
    }

    @Test
    void validatesIpv4AndIpv6SyntaxStrictly() {
        assertThat(ClientIpFilter.isValidIp("203.0.113.7")).isTrue();
        assertThat(ClientIpFilter.isValidIp("2001:db8::1")).isTrue();
        assertThat(ClientIpFilter.isValidIp("::ffff:192.0.2.1")).isTrue();

        for (String invalid : new String[] {
                "999.1.1.1", "01.2.3.4", "1:2:3:4:5:6:7", "1:2:3:4:5:6:7:8:9",
                "2001::db8::1", "2001:db8:::1", "::ffff:999.1.1.1", "fe80::1%eth0"
        }) {
            assertThat(ClientIpFilter.isValidIp(invalid)).as(invalid).isFalse();
        }
    }
}
