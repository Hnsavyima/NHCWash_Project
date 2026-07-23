package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.entities.Role;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.EmployeeSubRole;
import com.nhcwash.backend.repositories.UserRepository;

class EmployeePermissionServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final EmployeePermissionService service = new EmployeePermissionService(userRepository);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(email, null, java.util.List.of()));
    }

    private static User user(String roleName, EmployeeSubRole subRole) {
        User u = new User();
        u.setUserId(1L);
        u.setEmail("staff@nhcwash.test");
        Role r = new Role();
        r.setName(roleName);
        u.setRole(r);
        u.setSubRole(subRole);
        return u;
    }

    @Test
    void receptionEmployee_allowed() {
        authenticateAs("staff@nhcwash.test");
        when(userRepository.findByEmail("staff@nhcwash.test"))
                .thenReturn(Optional.of(user(RoleNames.EMPLOYEE, EmployeeSubRole.RECEPTION)));

        assertThatCode(() -> service.assertCanRecordOnsitePayment(10L)).doesNotThrowAnyException();
    }

    @Test
    void livraisonEmployee_forbidden() {
        authenticateAs("staff@nhcwash.test");
        when(userRepository.findByEmail("staff@nhcwash.test"))
                .thenReturn(Optional.of(user(RoleNames.EMPLOYEE, EmployeeSubRole.LIVRAISON)));

        assertThatThrownBy(() -> service.assertCanRecordOnsitePayment(10L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("receptionRequired");
    }

    @Test
    void admin_allowed_evenWithoutSubRole() {
        authenticateAs("admin@nhcwash.test");
        when(userRepository.findByEmail("admin@nhcwash.test"))
                .thenReturn(Optional.of(user(RoleNames.ADMIN, null)));

        assertThatCode(() -> service.assertCanRecordOnsitePayment(10L)).doesNotThrowAnyException();
    }
}
