package com.nhcwash.backend.models.dtos;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nhcwash.backend.models.enumerations.PaymentMethod;
import com.nhcwash.backend.models.enumerations.PaymentProvider;
import com.nhcwash.backend.models.enumerations.PaymentStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Paiement associé à une commande (Stripe ou paiement manuel).")
public class PaymentDTO {
    @Schema(description = "Identifiant du paiement.", example = "1")
    private Long id;
    @Schema(description = "Identifiant de la commande liée.", example = "18")
    private Long orderId;
    @Schema(description = "Montant.", example = "29.50")
    private BigDecimal amount;
    @Schema(description = "Devise.", example = "EUR")
    private String currency;
    @Schema(description = "Fournisseur de paiement.", example = "STRIPE")
    private PaymentProvider provider;
    @Schema(description = "Méthode de paiement.", example = "CARD")
    private PaymentMethod method;
    @Schema(description = "Statut du paiement.", example = "SUCCEEDED")
    private PaymentStatus status;
    @Schema(description = "Identifiant de transaction côté fournisseur (si applicable).", example = "pi_123456789")
    private String providerTxId;
    @Schema(description = "Date de paiement (si payé).")
    private LocalDateTime paidAt;
    @Schema(description = "Date de création du paiement.")
    private LocalDateTime createdAt;
}
