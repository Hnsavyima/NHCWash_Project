package com.nhcwash.backend.configs;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    private static MockHttpServletResponse fire(RateLimitFilter filter, String method, String uri, String ip)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void throttlesLoginAfterTenAttemptsPerMinute() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        int allowed = 0;
        int blocked = 0;
        for (int i = 0; i < 15; i++) {
            int status = fire(filter, "POST", "/api/auth/login", "10.0.0.1").getStatus();
            if (status == 429) {
                blocked++;
            } else {
                allowed++;
            }
        }
        assertThat(allowed).isEqualTo(10);
        assertThat(blocked).isEqualTo(5);
    }

    @Test
    void separateIpsHaveSeparateBuckets() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        for (int i = 0; i < 10; i++) {
            fire(filter, "POST", "/api/auth/login", "10.0.0.1");
        }
        // A different IP is unaffected by the first IP's exhausted quota.
        assertThat(fire(filter, "POST", "/api/auth/login", "10.0.0.2").getStatus()).isNotEqualTo(429);
    }

    @Test
    void doesNotThrottleNonAuthEndpoints() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        for (int i = 0; i < 20; i++) {
            assertThat(fire(filter, "GET", "/api/services", "10.0.0.3").getStatus()).isNotEqualTo(429);
        }
    }

    @Test
    void throttlesContactFormAfterTenSubmissionsPerMinute() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        int allowed = 0;
        int blocked = 0;
        for (int i = 0; i < 15; i++) {
            int status = fire(filter, "POST", "/api/contact", "10.0.0.4").getStatus();
            if (status == 429) {
                blocked++;
            } else {
                allowed++;
            }
        }
        assertThat(allowed).isEqualTo(10);
        assertThat(blocked).isEqualTo(5);
    }

    @Test
    void doesNotThrottleContactFormOnGet() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        for (int i = 0; i < 20; i++) {
            assertThat(fire(filter, "GET", "/api/contact", "10.0.0.5").getStatus()).isNotEqualTo(429);
        }
    }
}
