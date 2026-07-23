package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import static org.mockito.Mockito.mock;

import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.dtos.AdminCreateUserDTO;
import com.nhcwash.backend.models.dtos.AdminUpdateUserDTO;
import com.nhcwash.backend.models.entities.Role;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.repositories.RoleRepository;
import com.nhcwash.backend.repositories.UserRepository;

@ExtendWith(MockitoExtension.class)
class UserServiceAdminTest {

    @Mock private UserRepository userRepository;
    @Mock private MailService mailService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RoleRepository roleRepository;
    @Mock private PasswordResetService passwordResetService;

    @InjectMocks private UserService userService;

    private static AdminCreateUserDTO createDto() {
        AdminCreateUserDTO dto = new AdminCreateUserDTO();
        dto.setFirstName("Nadia");
        dto.setLastName("Sav");
        dto.setEmail("nadia@example.com");
        dto.setPhone("+32 470 12 34 56");
        dto.setPreferredLanguage("FR");
        return dto;
    }

    @Test
    void createClient_success_bootstrapsRandomPasswordAndSendsResetEmail() {
        when(userRepository.existsByEmail("nadia@example.com")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("HASHED");
        Role clientRole = new Role();
        clientRole.setName(RoleNames.CLIENT);
        when(roleRepository.findByName(RoleNames.CLIENT)).thenReturn(Optional.of(clientRole));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User created = userService.createUserByAdmin(createDto());

        assertThat(created.getEmail()).isEqualTo("nadia@example.com");
        assertThat(created.getRole().getName()).isEqualTo(RoleNames.CLIENT);
        assertThat(created.getIsActive()).isTrue();
        // Password is a random bootstrap hash, never the plaintext / never surfaced.
        assertThat(created.getPasswordHash()).isEqualTo("HASHED");
        // Reuses the existing reset-token flow so the user sets their own password.
        verify(passwordResetService).requestPasswordReset("nadia@example.com");
    }

    @Test
    void createClient_realBcrypt_bootstrapPasswordIsUnder72Bytes() {
        // Regression guard for the "password cannot be more than 72 bytes" 500: run the REAL encoder
        // against the generated bootstrap password. Mocked encoders never exercise BCrypt's length limit.
        UserRepository repo = mock(UserRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        PasswordResetService prs = mock(PasswordResetService.class);
        MailService mail = mock(MailService.class);
        PasswordEncoder realEncoder = new BCryptPasswordEncoder();
        UserService service = new UserService(repo, mail, realEncoder, roleRepo, prs);

        when(repo.existsByEmail("nadia@example.com")).thenReturn(false);
        Role clientRole = new Role();
        clientRole.setName(RoleNames.CLIENT);
        when(roleRepo.findByName(RoleNames.CLIENT)).thenReturn(Optional.of(clientRole));
        when(repo.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User created = service.createUserByAdmin(createDto());

        assertThat(created.getPasswordHash()).isNotNull();
        assertThat(created.getPasswordHash()).startsWith("$2"); // BCrypt hash prefix
    }

    @Test
    void createClient_duplicateEmail_conflict() {
        when(userRepository.existsByEmail("nadia@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.createUserByAdmin(createDto()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("email");
        verify(userRepository, never()).save(any(User.class));
        verify(passwordResetService, never()).requestPasswordReset(anyString());
    }

    @Test
    void createClient_adminRole_rejected() {
        AdminCreateUserDTO dto = createDto();
        dto.setRole("ROLE_ADMIN");

        assertThatThrownBy(() -> userService.createUserByAdmin(dto))
                .isInstanceOf(ResponseStatusException.class);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createEmployee_withSubRole_success() {
        AdminCreateUserDTO dto = createDto();
        dto.setRole("EMPLOYEE");
        dto.setSubRole("LIVRAISON");
        when(userRepository.existsByEmail("nadia@example.com")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("HASHED");
        Role employeeRole = new Role();
        employeeRole.setName(RoleNames.EMPLOYEE);
        when(roleRepository.findByName(RoleNames.EMPLOYEE)).thenReturn(Optional.of(employeeRole));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User created = userService.createUserByAdmin(dto);

        assertThat(created.getRole().getName()).isEqualTo(RoleNames.EMPLOYEE);
        assertThat(created.getSubRole()).isEqualTo(com.nhcwash.backend.models.enumerations.EmployeeSubRole.LIVRAISON);
        verify(passwordResetService).requestPasswordReset("nadia@example.com");
    }

    @Test
    void createEmployee_withoutSubRole_rejected() {
        AdminCreateUserDTO dto = createDto();
        dto.setRole("EMPLOYEE");
        // no sub-role

        assertThatThrownBy(() -> userService.createUserByAdmin(dto))
                .isInstanceOf(ResponseStatusException.class);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createClient_ignoresSubRole() {
        AdminCreateUserDTO dto = createDto();
        dto.setRole("CLIENT");
        dto.setSubRole("RECEPTION"); // must be ignored for a client
        when(userRepository.existsByEmail("nadia@example.com")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("HASHED");
        Role clientRole = new Role();
        clientRole.setName(RoleNames.CLIENT);
        when(roleRepository.findByName(RoleNames.CLIENT)).thenReturn(Optional.of(clientRole));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User created = userService.createUserByAdmin(dto);

        assertThat(created.getRole().getName()).isEqualTo(RoleNames.CLIENT);
        assertThat(created.getSubRole()).isNull();
    }

    @Test
    void adminUpdate_changesEditableFields() {
        User existing = new User();
        existing.setUserId(7L);
        existing.setEmail("keep@example.com");
        when(userRepository.findById(7L)).thenReturn(Optional.of(existing));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        AdminUpdateUserDTO dto = new AdminUpdateUserDTO();
        dto.setFirstName("New");
        dto.setLastName("Name");
        dto.setPhone("+32470");
        dto.setPreferredLanguage("EN");

        User updated = userService.adminUpdateUser(7L, dto);

        assertThat(updated.getFirstName()).isEqualTo("New");
        assertThat(updated.getPhone()).isEqualTo("+32470");
        assertThat(updated.getPreferredLanguage()).isEqualTo("EN");
        // Email is untouched by admin edit.
        assertThat(updated.getEmail()).isEqualTo("keep@example.com");
    }

    @Test
    void adminResetPassword_reusesResetFlow() {
        User target = new User();
        target.setUserId(9L);
        target.setEmail("target@example.com");
        when(userRepository.findById(9L)).thenReturn(Optional.of(target));

        userService.adminResetPassword(9L, 1L);

        verify(passwordResetService).requestPasswordReset("target@example.com");
    }

    @Test
    void adminResetPassword_selfTarget_blocked() {
        assertThatThrownBy(() -> userService.adminResetPassword(1L, 1L))
                .isInstanceOf(ResponseStatusException.class);
        verify(passwordResetService, never()).requestPasswordReset(anyString());
        verify(userRepository, never()).findById(any());
    }
}
