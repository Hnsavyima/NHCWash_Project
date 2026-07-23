package com.nhcwash.backend.configs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.EmployeeSubRole;
import com.nhcwash.backend.repositories.UserRepository;

class EmployeeSubRoleBackfillInitializerTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final EmployeeSubRoleBackfillInitializer initializer =
            new EmployeeSubRoleBackfillInitializer(userRepository);

    @Test
    void defaultsNullSubRoleEmployeesToReception() {
        User emp = new User();
        emp.setUserId(1L);
        when(userRepository.findByRole_NameAndSubRoleIsNull(RoleNames.EMPLOYEE)).thenReturn(List.of(emp));

        initializer.run(null);

        assertThat(emp.getSubRole()).isEqualTo(EmployeeSubRole.RECEPTION);
        verify(userRepository).saveAll(anyList());
    }

    @Test
    void isIdempotent_whenNothingMissing() {
        when(userRepository.findByRole_NameAndSubRoleIsNull(RoleNames.EMPLOYEE)).thenReturn(List.of());

        initializer.run(null);

        verify(userRepository, never()).saveAll(anyList());
    }
}
