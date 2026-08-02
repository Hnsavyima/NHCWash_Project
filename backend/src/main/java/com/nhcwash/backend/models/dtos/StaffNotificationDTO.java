package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * Une notification back-office, du point de vue de l'utilisateur qui la demande.
 *
 * <p>{@code readAt} est celui de l'appelant et de personne d'autre : l'état de lecture est porté par la
 * ligne du destinataire, si bien qu'aucun champ de ce DTO ne peut exposer l'état d'un collègue.
 *
 * <p>Les champs client se limitent à ceux que la liste déroulante affiche déjà (nom d'affichage, total,
 * statut) — ni email, ni téléphone, ni adresse.
 */
@Data
@Schema(description = "Notification destinée au personnel (vue du destinataire courant).")
public class StaffNotificationDTO {

    @Schema(description = "Identifiant de la notification.", example = "42")
    private Long id;

    @Schema(description = "Nature de l'événement.", example = "ORDER_PLACED")
    private String type;

    @Schema(description = "Identifiant de la commande concernée (null si le type n'en vise aucune).", example = "910")
    private Long orderId;

    @Schema(description = "Référence publique de la commande.", example = "CMD-910")
    private String orderReference;

    @Schema(description = "Nom d'affichage du client.", example = "Jean Dupont")
    private String clientName;

    @Schema(description = "Montant total de la commande.", example = "35.50")
    private java.math.BigDecimal totalAmount;

    @Schema(description = "Statut courant de la commande (l'événement, lui, ne change pas).", example = "PENDING")
    private String orderStatus;

    @Schema(description = "Date de l'événement (ISO-8601).", example = "2026-08-02T14:31:05")
    private String createdAt;

    @Schema(description = "Date de lecture par l'appelant ; null si non lue.", example = "2026-08-02T14:35:00")
    private String readAt;
}
