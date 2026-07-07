package com.nhcwash.backend.models.constants;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

class PasswordRulesTest {

    private static final Pattern POLICY = Pattern.compile(PasswordRules.PATTERN);

    @Test
    void acceptsPasswordWithMinLengthDigitAndSpecial() {
        assertThat(POLICY.matcher("Abcdef1!").matches()).isTrue();
    }

    @Test
    void rejectsTooShort() {
        assertThat(POLICY.matcher("Ab1!").matches()).isFalse();
    }

    @Test
    void rejectsWithoutDigit() {
        assertThat(POLICY.matcher("Abcdefg!").matches()).isFalse();
    }

    @Test
    void rejectsWithoutSpecialChar() {
        assertThat(POLICY.matcher("Abcdefg1").matches()).isFalse();
    }
}
