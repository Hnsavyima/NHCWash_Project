package com.nhcwash.backend.configs;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.EmployeeSubRole;
import com.nhcwash.backend.repositories.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Idempotent backfill: any EMPLOYEE account without a sub-role (e.g. the dev-seeded employee, or rows
 * predating A5) is defaulted to {@link EmployeeSubRole#RECEPTION} on startup. Runs in every profile and
 * is a no-op once all employees have a sub-role.
 */
@Component
@Order(50)
@RequiredArgsConstructor
@Slf4j
public class EmployeeSubRoleBackfillInitializer implements ApplicationRunner {

    private final UserRepository userRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<User> missing = userRepository.findByRole_NameAndSubRoleIsNull(RoleNames.EMPLOYEE);
        if (missing.isEmpty()) {
            return;
        }
        for (User u : missing) {
            u.setSubRole(EmployeeSubRole.RECEPTION);
        }
        userRepository.saveAll(missing);
        log.info("AUDIT employee-subrole-backfill defaulted {} employee account(s) to RECEPTION", missing.size());
    }
}
