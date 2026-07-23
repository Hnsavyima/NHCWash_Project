package com.nhcwash.backend.models.dtos;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Représentation d'une commande (client ou back-office).")
public class OrderDTO {
    @Schema(description = "Identifiant de la commande.", example = "18")
    private Long id;

    @Schema(description = "Statut de la commande.", example = "PENDING")
    private String status;

    @Schema(description = "Prix total de la commande.", example = "29.50")
    private Double totalPrice;

    @Schema(description = "Date de création (format texte).", example = "2026-05-07T15:00:00")
    private String createdAt;

    @Schema(description = "Instructions optionnelles.", example = "Déposer au concierge.")
    private String instructions;

    @Schema(description = "Consentement à l'exécution immédiate du service (avant fin du délai de rétractation).", example = "true")
    private boolean immediateExecutionConsent;

    @Schema(description = "Lignes de commande.")
    private List<OrderItemDTO> items;

    @Schema(description = "Statut de paiement.", example = "SUCCEEDED")
    private String paymentStatus;

    /** {@code ONLINE} or {@code CASH_ON_SITE}; omitted in JSON for legacy rows → treat as online. */
    @Schema(description = "Mode de paiement (ONLINE ou CASH_ON_SITE).", example = "ONLINE")
    private String checkoutPaymentMode;
    /** {@code HOME_DELIVERY} or {@code IN_STORE}; lets staff distinguish a home round from an in-store drop-off. */
    @Schema(description = "Mode de remise (HOME_DELIVERY ou IN_STORE).", example = "HOME_DELIVERY")
    private String fulfillmentMode;
    /** Minimum hours between pickup end and delivery start = max(estimatedDelayHours) of non-system items, fallback 48. */
    @Schema(description = "Délai de traitement (heures) entre collecte et livraison.", example = "48")
    private Integer turnaroundHours;
    /** Payment method of the succeeded payment, when any (e.g. CARD, CASH, POS_TERMINAL). */
    @Schema(description = "Méthode de paiement effective (si payé).", example = "CARD")
    private String paymentMethod;
    /** Populated for staff listings when the client is loaded on the order. */
    @Schema(description = "Prénom client (staff).", example = "Nadia")
    private String clientFirstName;
    @Schema(description = "Nom client (staff).", example = "Sav")
    private String clientLastName;
    @Schema(description = "Email client (staff).", example = "client@nhcwash.local")
    private String clientEmail;
    /** Full display name for staff tables (first + last, or email if names missing). */
    @Schema(description = "Nom complet client (staff).", example = "Nadia Sav")
    private String clientName;

    /** Set when the order has been refunded (ISO-8601 local). */
    @Schema(description = "Date de remboursement (si remboursée).", example = "2026-05-07T16:00:00")
    private String refundDate;
    /** e.g. STRIPE_API, MANUAL_CASH, MANUAL_POS */
    @Schema(description = "Méthode de remboursement (si remboursée).", example = "STRIPE_API")
    private String refundMethod;
    /** Stripe refund id or manual note. */
    @Schema(description = "Référence de remboursement (id Stripe ou note).", example = "re_123456789")
    private String refundReference;

    /** Status transition trail (oldest first); populated on single-order views. */
    @Schema(description = "Historique des changements de statut (du plus ancien au plus récent).")
    private List<OrderStatusHistoryDTO> statusHistory;
}
