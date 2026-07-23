package com.nhcwash.backend.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.nhcwash.backend.configs.JwtUtils;
import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.dtos.MultipartSignupRequest;
import com.nhcwash.backend.models.entities.Role;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.repositories.RoleRepository;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.FileStorageService;
import com.nhcwash.backend.services.MailService;
import com.nhcwash.backend.services.PasswordResetService;

/**
 * Happy-path: when a signup passes validation (both consents true), the created account is stamped with
 * both consent timestamps. (Rejection of false/missing consent is covered by
 * {@code MultipartSignupRequestValidationTest} — bean validation runs before this controller body.)
 */
@ExtendWith(MockitoExtension.class)
class AuthControllerRegisterConsentTest {

    @Mock private AuthenticationManager authenticationManager;
    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private PasswordEncoder encoder;
    @Mock private JwtUtils jwtUtils;
    @Mock private FileStorageService fileStorageService;
    @Mock private MailService mailService;
    @Mock private PasswordResetService passwordResetService;

    @InjectMocks private AuthController authController;

    @Test
    void register_withBothConsents_stampsConsentTimestamps() {
        MultipartSignupRequest dto = new MultipartSignupRequest();
        dto.setEmail("jane@example.com");
        dto.setPassword("Abcdef1!");
        dto.setFirstName("Jane");
        dto.setLastName("Doe");
        dto.setPhone("+32 470 12 34 56");
        dto.setPreferredLanguage("FR");
        dto.setAcceptedTerms(true);
        dto.setAcceptedPrivacyPolicy(true);

        when(userRepository.existsByEmail("jane@example.com")).thenReturn(false);
        when(userRepository.existsByPhone(anyString())).thenReturn(false);
        when(encoder.encode(anyString())).thenReturn("HASH");
        Role clientRole = new Role();
        clientRole.setName(RoleNames.CLIENT);
        when(roleRepository.findByName(RoleNames.CLIENT)).thenReturn(Optional.of(clientRole));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        authController.registerUser(dto, null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        org.mockito.Mockito.verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getTermsAcceptedAt()).isNotNull();
        assertThat(saved.getValue().getPrivacyPolicyAcceptedAt()).isNotNull();
    }
}
