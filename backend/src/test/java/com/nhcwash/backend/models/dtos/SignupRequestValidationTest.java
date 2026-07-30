package com.nhcwash.backend.models.dtos;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Same mandatory-consent guard as {@code MultipartSignupRequestValidationTest}, applied to the JSON
 * signup DTO. No controller consumes {@link SignupRequest} today ({@code POST /api/auth/register}
 * is multipart-only), so this test is a regression fence: if a JSON endpoint is ever added, bean
 * validation rejects the payload (→ HTTP 400, before any account is created) unless BOTH
 * {@code acceptedTerms} and {@code acceptedPrivacyPolicy} are explicitly true.
 */
class SignupRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        if (factory != null) {
            factory.close();
        }
    }

    /** A DTO valid on every field except the consent flags (caller sets those per test). */
    private static SignupRequest validBase() {
        SignupRequest r = new SignupRequest();
        r.setEmail("jane@example.com");
        r.setPassword("Abcdef1!");
        r.setFirstName("Jane");
        r.setLastName("Doe");
        r.setPhone("+32 470 12 34 56");
        r.setPreferredLanguage("FR");
        return r;
    }

    private static boolean hasViolationOn(Set<ConstraintViolation<SignupRequest>> v, String field) {
        return v.stream().anyMatch(cv -> cv.getPropertyPath().toString().equals(field));
    }

    @Test
    void bothConsentsTrue_passes() {
        SignupRequest r = validBase();
        r.setAcceptedTerms(true);
        r.setAcceptedPrivacyPolicy(true);
        assertThat(validator.validate(r)).isEmpty();
    }

    @Test
    void termsFalse_isRejected() {
        SignupRequest r = validBase();
        r.setAcceptedTerms(false);
        r.setAcceptedPrivacyPolicy(true);
        assertThat(hasViolationOn(validator.validate(r), "acceptedTerms")).isTrue();
    }

    @Test
    void privacyFalse_isRejected() {
        SignupRequest r = validBase();
        r.setAcceptedTerms(true);
        r.setAcceptedPrivacyPolicy(false);
        assertThat(hasViolationOn(validator.validate(r), "acceptedPrivacyPolicy")).isTrue();
    }

    @Test
    void missingConsent_defaultsFalse_isRejected() {
        // Flags absent from the JSON body → boolean defaults to false → rejected on both fields.
        SignupRequest r = validBase();
        Set<ConstraintViolation<SignupRequest>> v = validator.validate(r);
        assertThat(hasViolationOn(v, "acceptedTerms")).isTrue();
        assertThat(hasViolationOn(v, "acceptedPrivacyPolicy")).isTrue();
    }
}
