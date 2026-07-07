package com.nhcwash.backend.configs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.util.ReflectionTestUtils;

class JwtUtilsTest {

    private JwtUtils jwtUtils;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        ReflectionTestUtils.setField(jwtUtils, "jwtSecret",
                "test-secret-key-that-is-long-enough-for-hmac-sha256-algorithm-0123456789");
        ReflectionTestUtils.setField(jwtUtils, "jwtExpirationMs", 3_600_000);
    }

    private static UsernamePasswordAuthenticationToken authOf(String email, String authority) {
        User principal = new User(email, "x", List.of(new SimpleGrantedAuthority(authority)));
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    @Test
    void generatesAndValidatesTokenRoundTrip() {
        String token = jwtUtils.generateJwtToken(authOf("client@nhcwash.be", "ROLE_CLIENT"));

        assertThat(jwtUtils.validateJwtToken(token)).isTrue();
        assertThat(jwtUtils.getUserNameFromJwtToken(token)).isEqualTo("client@nhcwash.be");
        assertThat(jwtUtils.getAuthoritiesFromJwtToken(token))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_CLIENT");
    }

    @Test
    void normalizesPlainRoleNameToSpringAuthority() {
        // A token carrying the plain "CLIENT" claim must resolve to the Spring authority "ROLE_CLIENT".
        String token = jwtUtils.generateJwtToken(authOf("u@nhcwash.be", "CLIENT"));

        assertThat(jwtUtils.getAuthoritiesFromJwtToken(token))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_CLIENT");
    }

    @Test
    void rejectsMalformedToken() {
        assertThat(jwtUtils.validateJwtToken("not.a.valid.jwt")).isFalse();
    }
}
