package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** One status transition of an order, exposed for the client/back-office tracking timeline (E2 / F10). */
@Data
@Schema(description = "Entrée d'historique de statut d'une commande.")
public class OrderStatusHistoryDTO {

    @Schema(description = "Statut précédent (null pour la création).", example = "RECEIVED")
    private String oldStatus;

    @Schema(description = "Nouveau statut.", example = "PROCESSING")
    private String newStatus;

    @Schema(description = "Auteur du changement (email), ou null si système/webhook.", example = "employe@nhcwash.be")
    private String changedBy;

    @Schema(description = "Date/heure du changement (ISO-8601).", example = "2026-07-07T15:30:00")
    private String changedAt;
}
