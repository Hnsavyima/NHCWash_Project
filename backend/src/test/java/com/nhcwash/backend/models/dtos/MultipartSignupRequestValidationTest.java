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
 * Server-side guard for the mandatory registration consent: a signup is rejected by bean validation
 * (→ HTTP 400, before the controller creates any account) unless BOTH {@code acceptedTerms} and
 * {@code acceptedPrivacyPolicy} are explicitly true. Runs the real Jakarta Bean Validation provider.
 */
class MultipartSignupRequestValidationTest {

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
    private static MultipartSignupRequest validBase() {
        MultipartSignupRequest r = new MultipartSignupRequest();
        r.setEmail("jane@example.com");
        r.setPassword("Abcdef1!");
        r.setFirstName("Jane");
        r.setLastName("Doe");
        r.setPhone("+32 470 12 34 56");
        r.setPreferredLanguage("FR");
        return r;
    }

    private static boolean hasViolationOn(Set<ConstraintViolation<MultipartSignupRequest>> v, String field) {
        return v.stream().anyMatch(cv -> cv.getPropertyPath().toString().equals(field));
    }

    @Test
    void bothConsentsTrue_passes() {
        MultipartSignupRequest r = validBase();
        r.setAcceptedTerms(true);
        r.setAcceptedPrivacyPolicy(true);
        assertThat(validator.validate(r)).isEmpty();
    }

    @Test
    void termsFalse_isRejected() {
        MultipartSignupRequest r = validBase();
        r.setAcceptedTerms(false);
        r.setAcceptedPrivacyPolicy(true);
        assertThat(hasViolationOn(validator.validate(r), "acceptedTerms")).isTrue();
    }

    @Test
    void privacyFalse_isRejected() {
        MultipartSignupRequest r = validBase();
        r.setAcceptedTerms(true);
        r.setAcceptedPrivacyPolicy(false);
        assertThat(hasViolationOn(validator.validate(r), "acceptedPrivacyPolicy")).isTrue();
    }

    @Test
    void missingConsent_defaultsFalse_isRejected() {
        // A DTO with the consent flags left unset (multipart field absent) → boolean defaults to false → rejected.
        MultipartSignupRequest r = validBase();
        Set<ConstraintViolation<MultipartSignupRequest>> v = validator.validate(r);
        assertThat(hasViolationOn(v, "acceptedTerms")).isTrue();
        assertThat(hasViolationOn(v, "acceptedPrivacyPolicy")).isTrue();
    }
}
