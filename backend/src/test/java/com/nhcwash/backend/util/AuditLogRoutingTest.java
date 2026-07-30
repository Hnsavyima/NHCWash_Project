package com.nhcwash.backend.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.entities.Role;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.EmployeeSubRole;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.EmployeePermissionService;

/**
 * Le fichier {@code logs/audit.log} est alimenté par le NOM du logger ("AUDIT"), pas par le texte du
 * message : c'est ce qui garantit qu'aucun log technique (Hibernate, Spring…) ne peut s'y retrouver.
 *
 * <p>Ces tests vérifient donc le routage plutôt que l'écriture disque : une action sensible réelle est
 * déclenchée, et on assert sur le logger qui a reçu l'événement. Un {@link ListAppender} est branché
 * sur les deux loggers candidats (le logger "AUDIT" et celui de la classe métier) pour prouver que la
 * ligne part bien sur le premier et plus sur le second.
 */
class AuditLogRoutingTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final EmployeePermissionService permissionService = new EmployeePermissionService(userRepository);

    private final Logger auditLogger = (Logger) LoggerFactory.getLogger(AuditLog.LOGGER_NAME);
    private final Logger serviceLogger = (Logger) LoggerFactory.getLogger(EmployeePermissionService.class);

    private final ListAppender<ILoggingEvent> auditEvents = new ListAppender<>();
    private final ListAppender<ILoggingEvent> serviceEvents = new ListAppender<>();

    @BeforeEach
    void attachAppenders() {
        auditEvents.start();
        serviceEvents.start();
        auditLogger.addAppender(auditEvents);
        serviceLogger.addAppender(serviceEvents);
    }

    @AfterEach
    void detachAppenders() {
        auditLogger.detachAppender(auditEvents);
        serviceLogger.detachAppender(serviceEvents);
        SecurityContextHolder.clearContext();
    }

    @Test
    void auditedAction_isEmittedOnTheDedicatedAuditLogger() {
        authenticateAs("livreur@nhcwash.test");
        when(userRepository.findByEmail("livreur@nhcwash.test"))
                .thenReturn(Optional.of(employee(EmployeeSubRole.LIVRAISON)));

        assertThatThrownBy(() -> permissionService.assertCanRecordOnsitePayment(42L))
                .isInstanceOf(ResponseStatusException.class);

        assertThat(auditEvents.list).hasSize(1);
        ILoggingEvent event = auditEvents.list.get(0);
        assertThat(event.getLoggerName()).isEqualTo("AUDIT");
        assertThat(event.getLevel()).isEqualTo(Level.WARN);
        // Le contenu du message est inchangé : préfixe "AUDIT " conservé, mêmes paires clé=valeur.
        assertThat(event.getFormattedMessage())
                .isEqualTo("AUDIT onsite-payment-denied by=livreur@nhcwash.test orderId=42 "
                        + "role=ROLE_EMPLOYEE subRole=LIVRAISON");
    }

    @Test
    void auditedAction_noLongerGoesThroughTheBusinessClassLogger() {
        authenticateAs("livreur@nhcwash.test");
        when(userRepository.findByEmail("livreur@nhcwash.test"))
                .thenReturn(Optional.of(employee(EmployeeSubRole.LIVRAISON)));

        assertThatThrownBy(() -> permissionService.assertCanRecordOnsitePayment(42L))
                .isInstanceOf(ResponseStatusException.class);

        // Sans cela, la ligne porterait le nom de la classe et n'atteindrait jamais l'appender AUDIT_FILE.
        assertThat(serviceEvents.list).isEmpty();
    }

    @Test
    void allowedAction_writesNothingToTheAuditTrail() {
        authenticateAs("reception@nhcwash.test");
        when(userRepository.findByEmail("reception@nhcwash.test"))
                .thenReturn(Optional.of(employee(EmployeeSubRole.RECEPTION)));

        permissionService.assertCanRecordOnsitePayment(42L);

        assertThat(auditEvents.list).isEmpty();
    }

    @Test
    void technicalLogs_neverReachTheAuditLogger() {
        LoggerFactory.getLogger(AuditLogRoutingTest.class).warn("AUDIT-looking message from a technical logger");

        // Le tri se fait sur le nom du logger : même un message commençant par "AUDIT" n'entre pas.
        assertThat(auditEvents.list).isEmpty();
    }

    // --- fixtures -----------------------------------------------------------------------------------

    private void authenticateAs(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(email, null, java.util.List.of()));
    }

    private static User employee(EmployeeSubRole subRole) {
        User u = new User();
        u.setUserId(1L);
        u.setEmail("staff@nhcwash.test");
        Role r = new Role();
        r.setName(RoleNames.EMPLOYEE);
        u.setRole(r);
        u.setSubRole(subRole);
        return u;
    }
}
