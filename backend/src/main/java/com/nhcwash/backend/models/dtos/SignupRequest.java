package com.nhcwash.backend.models.dtos;

import com.nhcwash.backend.models.constants.PasswordRules;
import com.nhcwash.backend.models.constants.PhoneRules;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * JSON signup payload. Currently wired to no controller — {@code POST /api/auth/register} only
 * accepts {@code multipart/form-data} ({@link MultipartSignupRequest}). The consent flags below
 * mirror the multipart DTO so that wiring a JSON endpoint later cannot reintroduce a path that
 * creates an account without recorded consent.
 */
@Data
public class SignupRequest {
    @NotBlank
    @Email
    private String email;

    @NotBlank
    @Pattern(regexp = PasswordRules.PATTERN, message = PasswordRules.MESSAGE)
    private String password;

    @NotBlank
    private String firstName;

    @NotBlank
    private String lastName;

    @NotBlank(message = "{error.phone.required}")
    @Pattern(regexp = PhoneRules.PATTERN, message = "{error.phone.invalid}")
    private String phone;

    @Size(max = 8)
    private String preferredLanguage;

    @AssertTrue(message = "{error.terms.required}")
    private boolean acceptedTerms;

    @AssertTrue(message = "{error.privacy.required}")
    private boolean acceptedPrivacyPolicy;
}
