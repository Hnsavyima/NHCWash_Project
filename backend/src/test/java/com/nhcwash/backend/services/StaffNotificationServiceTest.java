package com.nhcwash.backend.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.StaffNotificationListDTO;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.Role;
import com.nhcwash.backend.models.entities.StaffNotification;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.StaffNotificationType;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.StaffNotificationRepository;
import com.nhcwash.backend.repositories.UserRepository;

/**
 * Cloisonnement par utilisateur de la cloche back-office.
 *
 * <p>La garantie centrale : le destinataire n'est JAMAIS un paramètre d'entrée. Chaque test vérifie que
 * l'identifiant transmis au dépôt est celui du jeton, et jamais celui que l'appelant viserait.
 */
@ExtendWith(MockitoExtension.class)
class StaffNotificationServiceTest {

    private static final long ADMIN_ID = 1L;
    private static final long EMPLOYEE_ID = 2L;

    @Mock private StaffNotificationRepository notificationRepository;
    @Mock private UserRepository userRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private DtoConverter dtoConverter;

    @InjectMocks private StaffNotificationService service;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    // --- fabriques ----------------------------------------------------------------------------------

    private static User staff(long id, String email, String roleName) {
        Role role = new Role();
        role.setName(roleName);
        User u = new User();
        u.setUserId(id);
        u.setEmail(email);
        u.setRole(role);
        u.setIsActive(true);
        u.setIsDeleted(false);
        return u;
    }

    /** Place le jeton de ce membre du personnel dans le contexte de sécurité. */
    private void authenticateAs(User user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getEmail(), "n/a",
                        List.of(new SimpleGrantedAuthority(user.getRole().getName()))));
        lenient().when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
    }

    // --- diffusion ----------------------------------------------------------------------------------

    @Test
    @DisplayName("Une commande crée une ligne par membre du personnel actif")
    void createsOneRowPerActiveStaffMember() {
        Order order = new Order();
        order.setOrderId(910L);
        when(orderRepository.findById(910L)).thenReturn(Optional.of(order));

        User admin = staff(ADMIN_ID, "admin@nhcwash.be", RoleNames.ADMIN);
        User employee = staff(EMPLOYEE_ID, "employee@nhcwash.be", RoleNames.EMPLOYEE);
        when(userRepository.findByRole_NameIn(any())).thenReturn(List.of(admin, employee));

        int created = service.createOrderPlacedNotifications(910L);

        assertEquals(2, created);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<StaffNotification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());

        List<StaffNotification> rows = captor.getValue();
        assertEquals(2, rows.size());
        assertTrue(rows.stream().allMatch(n -> n.getType() == StaffNotificationType.ORDER_PLACED));
        assertTrue(rows.stream().allMatch(n -> n.getOrder() == order));
        assertTrue(rows.stream().allMatch(n -> n.getReadAt() == null), "une notification naît non lue");
        assertEquals(List.of(ADMIN_ID, EMPLOYEE_ID),
                rows.stream().map(n -> n.getRecipient().getUserId()).toList());
    }

    @Test
    @DisplayName("Les comptes suspendus ou archivés ne reçoivent rien")
    void skipsInactiveAndDeletedStaff() {
        Order order = new Order();
        order.setOrderId(910L);
        when(orderRepository.findById(910L)).thenReturn(Optional.of(order));

        User active = staff(ADMIN_ID, "admin@nhcwash.be", RoleNames.ADMIN);
        User suspended = staff(3L, "suspendu@nhcwash.be", RoleNames.EMPLOYEE);
        suspended.setIsActive(false);
        User archived = staff(4L, "archive@nhcwash.be", RoleNames.EMPLOYEE);
        archived.setIsDeleted(true);
        when(userRepository.findByRole_NameIn(any())).thenReturn(List.of(active, suspended, archived));

        assertEquals(1, service.createOrderPlacedNotifications(910L));
    }

    @Test
    @DisplayName("Une commande disparue ne fait pas échouer la diffusion")
    void missingOrderIsIgnored() {
        when(orderRepository.findById(999L)).thenReturn(Optional.empty());

        assertEquals(0, service.createOrderPlacedNotifications(999L));
        verify(notificationRepository, never()).saveAll(any());
    }

    // --- compteur par utilisateur -------------------------------------------------------------------

    @Test
    @DisplayName("Le compteur de non-lues est celui de l'appelant, pas un total global")
    void unreadCountIsScopedToCaller() {
        User admin = staff(ADMIN_ID, "admin@nhcwash.be", RoleNames.ADMIN);
        authenticateAs(admin);
        when(notificationRepository.findTop15ByRecipient_UserIdOrderByCreatedAtDesc(ADMIN_ID))
                .thenReturn(List.of());
        when(notificationRepository.countByRecipient_UserIdAndReadAtIsNull(ADMIN_ID)).thenReturn(3L);

        StaffNotificationListDTO result = service.listForCurrentUser();

        assertEquals(3L, result.getUnreadCount());
        // Le dépôt n'est interrogé que pour l'identifiant du jeton.
        verify(notificationRepository).countByRecipient_UserIdAndReadAtIsNull(ADMIN_ID);
        verify(notificationRepository, never()).countByRecipient_UserIdAndReadAtIsNull(EMPLOYEE_ID);
    }

    @Test
    @DisplayName("Deux utilisateurs lisent chacun leur propre compteur")
    void eachUserSeesOwnCount() {
        User admin = staff(ADMIN_ID, "admin@nhcwash.be", RoleNames.ADMIN);
        User employee = staff(EMPLOYEE_ID, "employee@nhcwash.be", RoleNames.EMPLOYEE);
        lenient().when(notificationRepository.findTop15ByRecipient_UserIdOrderByCreatedAtDesc(anyLong()))
                .thenReturn(List.of());
        lenient().when(notificationRepository.countByRecipient_UserIdAndReadAtIsNull(ADMIN_ID)).thenReturn(0L);
        lenient().when(notificationRepository.countByRecipient_UserIdAndReadAtIsNull(EMPLOYEE_ID)).thenReturn(5L);

        authenticateAs(admin);
        assertEquals(0L, service.listForCurrentUser().getUnreadCount());

        SecurityContextHolder.clearContext();
        authenticateAs(employee);
        assertEquals(5L, service.listForCurrentUser().getUnreadCount());
    }

    // --- marquage -----------------------------------------------------------------------------------

    @Test
    @DisplayName("Marquer comme lu porte sur l'identifiant du jeton, pas sur un paramètre")
    void markReadIsScopedToCallerId() {
        User employee = staff(EMPLOYEE_ID, "employee@nhcwash.be", RoleNames.EMPLOYEE);
        authenticateAs(employee);
        when(notificationRepository.markReadForRecipient(eq(42L), eq(EMPLOYEE_ID), any(LocalDateTime.class)))
                .thenReturn(1);
        when(notificationRepository.countByRecipient_UserIdAndReadAtIsNull(EMPLOYEE_ID)).thenReturn(2L);

        assertEquals(2L, service.markRead(42L));

        // L'identifiant du destinataire transmis au dépôt est celui du jeton — jamais celui d'un autre.
        verify(notificationRepository)
                .markReadForRecipient(eq(42L), eq(EMPLOYEE_ID), any(LocalDateTime.class));
        verify(notificationRepository, never())
                .markReadForRecipient(anyLong(), eq(ADMIN_ID), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("Viser la notification d'un collègue est un no-op : rien n'est modifié, aucune erreur")
    void markingAnotherUsersNotificationIsAScopedNoOp() {
        User employee = staff(EMPLOYEE_ID, "employee@nhcwash.be", RoleNames.EMPLOYEE);
        authenticateAs(employee);
        // La notification 42 appartient à l'admin : la requête bornée ne modifie aucune ligne.
        when(notificationRepository.markReadForRecipient(eq(42L), eq(EMPLOYEE_ID), any(LocalDateTime.class)))
                .thenReturn(0);
        when(notificationRepository.countByRecipient_UserIdAndReadAtIsNull(EMPLOYEE_ID)).thenReturn(7L);

        // Pas d'exception : un 404 confirmerait l'existence de la ligne d'autrui.
        assertEquals(7L, service.markRead(42L));
    }

    @Test
    @DisplayName("Marquer comme lu est idempotent")
    void markReadIsIdempotent() {
        User admin = staff(ADMIN_ID, "admin@nhcwash.be", RoleNames.ADMIN);
        authenticateAs(admin);
        // Premier appel : 1 ligne modifiée. Second : 0, car la clause « readAt is null » ne matche plus.
        when(notificationRepository.markReadForRecipient(eq(42L), eq(ADMIN_ID), any(LocalDateTime.class)))
                .thenReturn(1, 0);
        when(notificationRepository.countByRecipient_UserIdAndReadAtIsNull(ADMIN_ID)).thenReturn(1L, 1L);

        assertEquals(1L, service.markRead(42L));
        assertEquals(1L, service.markRead(42L), "le second marquage ne change plus le compteur");
    }

    @Test
    @DisplayName("Tout marquer comme lu ne touche que mes lignes")
    void markAllReadIsScopedToCaller() {
        User admin = staff(ADMIN_ID, "admin@nhcwash.be", RoleNames.ADMIN);
        authenticateAs(admin);
        when(notificationRepository.markAllReadForRecipient(eq(ADMIN_ID), any(LocalDateTime.class)))
                .thenReturn(4);
        when(notificationRepository.countByRecipient_UserIdAndReadAtIsNull(ADMIN_ID)).thenReturn(0L);

        assertEquals(0L, service.markAllRead());
        verify(notificationRepository).markAllReadForRecipient(eq(ADMIN_ID), any(LocalDateTime.class));
        verify(notificationRepository, never())
                .markAllReadForRecipient(eq(EMPLOYEE_ID), any(LocalDateTime.class));
    }

    /**
     * Garde-fou de régression.
     *
     * <p>Ce service écrit depuis un rappel {@code afterCommit}. En propagation par défaut
     * ({@code REQUIRED}), l'appel se rattacherait à la transaction DÉJÀ VALIDÉE encore liée au thread et
     * les {@code INSERT} seraient silencieusement perdus : le code s'exécute, la trace s'affiche, et la
     * table reste vide. Ce défaut est passé au travers de tous les tests unitaires (le dépôt est simulé)
     * et n'a été détecté qu'à l'exécution réelle.
     *
     * <p>Ce test ne prouve pas le comportement transactionnel — il verrouille l'annotation qui le
     * conditionne, ce qu'un test à dépôt simulé peut faire sans base de données.
     */
    @Test
    @DisplayName("La diffusion doit rester en REQUIRES_NEW (écriture après commit)")
    void broadcastMustUseRequiresNew() throws NoSuchMethodException {
        var method = StaffNotificationService.class.getMethod("createOrderPlacedNotifications", Long.class);
        var tx = method.getAnnotation(org.springframework.transaction.annotation.Transactional.class);

        assertEquals(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW,
                tx.propagation(),
                "sans REQUIRES_NEW, les notifications sont écrites dans une transaction déjà validée "
                        + "et disparaissent sans erreur");
    }

    // --- absence de contexte ------------------------------------------------------------------------

    @Test
    @DisplayName("Sans jeton, la lecture est refusée plutôt que rattachée à un utilisateur arbitraire")
    void anonymousCallIsRejected() {
        SecurityContextHolder.clearContext();
        assertThrows(ResponseStatusException.class, () -> service.listForCurrentUser());
        verify(notificationRepository, never()).countByRecipient_UserIdAndReadAtIsNull(anyLong());
    }
}
