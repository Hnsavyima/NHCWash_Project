package com.nhcwash.backend.services;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.StaffNotificationDTO;
import com.nhcwash.backend.models.dtos.StaffNotificationListDTO;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.StaffNotification;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.StaffNotificationType;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.StaffNotificationRepository;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.util.AuditLog;
import com.nhcwash.backend.util.SecurityUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Notifications back-office (ADMIN + EMPLOYEE). Rien de tout ceci n'est visible d'un client.
 *
 * <p>À ne pas confondre avec {@link NotificationService}, qui envoie les <b>emails</b> de changement de
 * statut aux clients. Celui-ci ne fait qu'écrire des lignes en base pour la cloche du back-office.
 *
 * <p><b>Cloisonnement par utilisateur.</b> Le destinataire n'est jamais accepté depuis une requête HTTP :
 * il est résolu à partir du jeton JWT ({@link SecurityUtils#currentUserEmailOrNull()}), et toutes les
 * requêtes du dépôt sont bornées à cet identifiant. Viser la notification d'un collègue ne peut donc rien
 * lire ni rien modifier.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StaffNotificationService {

    /** Rôles destinataires. Un client n'y figure pas et ne recevra donc jamais de notification. */
    private static final List<String> STAFF_ROLES = List.of(RoleNames.ADMIN, RoleNames.EMPLOYEE);

    private final StaffNotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final DtoConverter dtoConverter;

    /**
     * Diffuse un événement {@code ORDER_PLACED} à tout le personnel actif.
     *
     * <p>Appelée <b>après le commit</b> de la création de commande : elle ne peut donc plus, par
     * construction, annuler la commande.
     *
     * <p><b>{@code REQUIRES_NEW} est obligatoire ici, et non un détail de réglage.</b> Dans un rappel
     * {@code afterCommit}, Spring garde la transaction <i>déjà validée</i> liée au thread jusqu'au
     * nettoyage final. Une méthode {@code @Transactional} par défaut ({@code REQUIRED}) s'y rattacherait
     * donc au lieu d'en ouvrir une nouvelle, et ses {@code INSERT} seraient <i>silencieusement perdus</i> :
     * le code s'exécute, la trace de log s'affiche, et aucune ligne n'atteint la base. C'est exactement ce
     * qui s'est produit avant ce correctif. Le patron existant du projet
     * ({@code NotificationService#sendOrderStatusUpdateEmail}) ne rencontre pas le problème parce qu'il est
     * en lecture seule — c'est la première écriture différée après commit de l'application.
     *
     * <p>Ne lève pas si la commande a disparu entre-temps : la notification est un confort d'exploitation,
     * pas une donnée dont dépend le parcours client.
     *
     * @return le nombre de destinataires effectivement notifiés
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int createOrderPlacedNotifications(Long orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null) {
            log.warn("Notification ORDER_PLACED ignorée : commande {} introuvable", orderId);
            return 0;
        }

        List<User> recipients = userRepository.findByRole_NameIn(STAFF_ROLES).stream()
                // Un compte suspendu ou archivé ne peut pas se connecter : lui écrire des lignes ne
                // ferait qu'alimenter une boîte que personne n'ouvrira.
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()) && !Boolean.TRUE.equals(u.getIsDeleted()))
                .toList();

        if (recipients.isEmpty()) {
            log.warn("Notification ORDER_PLACED ignorée : aucun membre du personnel actif");
            return 0;
        }

        List<StaffNotification> rows = recipients.stream().map(recipient -> {
            StaffNotification n = new StaffNotification();
            n.setType(StaffNotificationType.ORDER_PLACED);
            n.setRecipient(recipient);
            n.setOrder(order);
            return n;
        }).collect(Collectors.toList());

        notificationRepository.saveAll(rows);
        log.info("Notification ORDER_PLACED : commande {} diffusée à {} destinataire(s)", orderId, rows.size());
        return rows.size();
    }

    /** Les 15 dernières notifications de l'appelant + son compteur de non-lues. */
    @Transactional(readOnly = true)
    public StaffNotificationListDTO listForCurrentUser() {
        Long userId = currentStaffUserId();
        List<StaffNotificationDTO> items =
                notificationRepository.findTop15ByRecipient_UserIdOrderByCreatedAtDesc(userId).stream()
                        .map(dtoConverter::toStaffNotificationDto)
                        .collect(Collectors.toList());
        long unread = notificationRepository.countByRecipient_UserIdAndReadAtIsNull(userId);
        return new StaffNotificationListDTO(items, unread);
    }

    /**
     * Marque une notification lue — <b>uniquement si elle appartient à l'appelant</b>.
     *
     * <p>Viser la ligne d'un collègue (ou un identifiant inexistant) est un no-op silencieux : 0 ligne
     * modifiée, aucune erreur. Un 404 distinguerait « n'existe pas » de « appartient à quelqu'un d'autre »
     * et confirmerait donc l'existence de la ligne d'autrui ; le no-op ne divulgue rien.
     *
     * @return le compteur de non-lues de l'appelant après l'opération
     */
    @Transactional
    public long markRead(Long notificationId) {
        Long userId = currentStaffUserId();
        int updated = notificationRepository.markReadForRecipient(notificationId, userId, LocalDateTime.now());
        if (updated == 0) {
            // Trace d'audit : utile pour distinguer une double-lecture bénigne d'une tentative répétée.
            log.debug("markRead sans effet (déjà lue, inexistante, ou hors périmètre) id={} user={}",
                    notificationId, userId);
        }
        return notificationRepository.countByRecipient_UserIdAndReadAtIsNull(userId);
    }

    /** Marque toutes MES notifications lues. Idempotent : un second appel ne modifie plus rien. */
    @Transactional
    public long markAllRead() {
        Long userId = currentStaffUserId();
        int updated = notificationRepository.markAllReadForRecipient(userId, LocalDateTime.now());
        log.debug("markAllRead : {} notification(s) marquée(s) lues pour l'utilisateur {}", updated, userId);
        return notificationRepository.countByRecipient_UserIdAndReadAtIsNull(userId);
    }

    /**
     * Identifiant du membre du personnel authentifié.
     *
     * <p>Seule source du destinataire dans tout ce service : aucun chemin ne permet de le fournir depuis
     * l'extérieur.
     */
    private Long currentStaffUserId() {
        String email = SecurityUtils.currentUserEmailOrNull();
        if (email == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return userRepository.findByEmail(email)
                .map(User::getUserId)
                .orElseThrow(() -> {
                    AuditLog.warn("AUDIT staff-notification-unknown-principal email={}", email);
                    return new ResponseStatusException(HttpStatus.UNAUTHORIZED);
                });
    }
}
