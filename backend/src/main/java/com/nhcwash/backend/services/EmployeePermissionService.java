package com.nhcwash.backend.services;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.EmployeeSubRole;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.util.AuditLog;
import com.nhcwash.backend.util.SecurityUtils;

import lombok.RequiredArgsConstructor;

/**
 * Sub-role authorization for staff actions. Admins are unrestricted; EMPLOYEE actions are gated by
 * {@link EmployeeSubRole}. Enforced server-side (the UI mirrors it, but this is the source of truth).
 */
@Service
@RequiredArgsConstructor
public class EmployeePermissionService {

    private final UserRepository userRepository;

    /**
     * Recording an on-site payment (E3) requires sub-role RECEPTION. Admins bypass. A LIVRAISON employee
     * (or any employee without RECEPTION) is rejected with 403 and the attempt is audit-logged.
     */
    public void assertCanRecordOnsitePayment(Long orderId) {
        String email = SecurityUtils.currentUserEmailOrNull();
        User user = email == null ? null : userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Non authentifié");
        }
        String roleName = user.getRole() != null ? user.getRole().getName() : "";
        if (RoleNames.ADMIN.equals(roleName)) {
            return; // admin is not restricted by sub-roles
        }
        if (RoleNames.EMPLOYEE.equals(roleName) && user.getSubRole() == EmployeeSubRole.RECEPTION) {
            return;
        }
        AuditLog.warn("AUDIT onsite-payment-denied by={} orderId={} role={} subRole={}",
                email, orderId, roleName, user.getSubRole());
        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "error.onsitePayment.receptionRequired");
    }
}
