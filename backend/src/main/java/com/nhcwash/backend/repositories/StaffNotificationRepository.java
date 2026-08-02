package com.nhcwash.backend.repositories;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nhcwash.backend.models.entities.StaffNotification;

/**
 * Toutes les méthodes sont <b>bornées au destinataire</b> : il n'existe volontairement aucune requête
 * capable de lire ou de modifier la ligne d'un autre utilisateur. L'identifiant du destinataire vient
 * toujours du jeton JWT, jamais d'un paramètre de requête.
 */
public interface StaffNotificationRepository extends JpaRepository<StaffNotification, Long> {

    /** Compteur de la pastille : mes notifications non lues. */
    long countByRecipient_UserIdAndReadAtIsNull(Long userId);

    /**
     * Les 15 dernières notifications du destinataire, plus récentes d'abord.
     *
     * <p>{@code @EntityGraph} charge la commande et son client dans la même requête : sans lui, le mapping
     * du DTO déclencherait deux SELECT supplémentaires par ligne (N+1).
     */
    @EntityGraph(attributePaths = { "order", "order.client" })
    List<StaffNotification> findTop15ByRecipient_UserIdOrderByCreatedAtDesc(Long userId);

    /**
     * Marque UNE notification lue, à condition qu'elle appartienne à l'appelant.
     *
     * <p>Le prédicat porte à la fois sur l'identifiant et sur le destinataire : viser la ligne d'un
     * collègue ne peut pas la modifier — la requête met 0 ligne à jour. {@code readAt is null} rend
     * l'opération idempotente (re-marquer une notification déjà lue ne réécrit pas l'horodatage).
     *
     * @return le nombre de lignes modifiées (0 = déjà lue, inexistante, ou appartenant à un autre)
     */
    @Modifying
    @Query("""
            update StaffNotification n
               set n.readAt = :now
             where n.notificationId = :id
               and n.recipient.userId = :userId
               and n.readAt is null
            """)
    int markReadForRecipient(@Param("id") Long id,
                             @Param("userId") Long userId,
                             @Param("now") LocalDateTime now);

    /** Marque toutes MES notifications non lues comme lues. */
    @Modifying
    @Query("""
            update StaffNotification n
               set n.readAt = :now
             where n.recipient.userId = :userId
               and n.readAt is null
            """)
    int markAllReadForRecipient(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}
