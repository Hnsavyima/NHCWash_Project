package com.nhcwash.backend.models.entities;

import java.time.LocalDateTime;

import com.nhcwash.backend.models.enumerations.StaffNotificationType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Notification back-office : <b>une ligne par (événement, destinataire)</b>.
 *
 * <p>Il n'existe pas de table « événement » séparée avec une table de liaison pour l'état de lecture.
 * Avec un effectif de quelques personnes, la diffusion coûte 2 à 5 lignes par commande, et en échange
 * « mes non-lues » est un simple {@code COUNT} indexé et « marquer mes notifications lues » un simple
 * {@code UPDATE} — sans jointure ni anti-jointure. L'état de lecture est donc porté par la ligne
 * elle-même ({@link #readAt}), ce qui le rend nativement propre à chaque utilisateur : aucune requête ne
 * peut exposer l'état de lecture d'un collègue puisqu'il vit dans une autre ligne.
 *
 * <p>{@link #order} est nullable à dessein : un futur type d'événement sans commande rattachée n'aura
 * pas besoin d'une migration.
 *
 * <p>La notification enregistre un <b>fait passé</b>, pas l'état courant de la commande. Une commande
 * ensuite annulée (par le personnel ou par le balayage des commandes abandonnées) conserve donc sa
 * notification : c'est le détail de commande qui montre l'état actuel.
 */
@Entity
@Table(name = "staff_notifications", indexes = {
        @Index(name = "idx_staff_notif_recipient_read", columnList = "recipient_user_id, read_at"),
        @Index(name = "idx_staff_notif_recipient_created", columnList = "recipient_user_id, created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class StaffNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_id")
    private Long notificationId;

    /**
     * {@code columnDefinition} explicite : sans lui, Hibernate génère un {@code ENUM} MySQL natif (comme
     * pour {@code orders.status}), et chaque nouveau type d'événement exigerait un {@code ALTER TABLE} —
     * or ce projet n'a pas d'outil de migration. En VARCHAR, ajouter une valeur à
     * {@link StaffNotificationType} ne touche pas au schéma.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 40, columnDefinition = "varchar(40)")
    private StaffNotificationType type;

    /** Membre du personnel à qui CETTE ligne appartient. Jamais renseigné depuis une requête HTTP. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_user_id", nullable = false)
    private User recipient;

    /** Commande concernée ; nullable pour les futurs types d'événements sans commande. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** {@code null} tant que le destinataire ne l'a pas ouverte. Horodatage plutôt que booléen : même
     *  coût de stockage, mais on sait <i>quand</i>. */
    @Column(name = "read_at")
    private LocalDateTime readAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
