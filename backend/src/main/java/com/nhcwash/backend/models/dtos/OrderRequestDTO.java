package com.nhcwash.backend.models.dtos;

import java.util.List;

import com.nhcwash.backend.models.enumerations.CheckoutPaymentMode;
import com.nhcwash.backend.models.enumerations.FulfillmentMode;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

@Data
@Schema(description = "Requête de création de commande (liste d'articles/services, instructions, mode de paiement).")
public class OrderRequestDTO {
    @NotEmpty
    @Valid
    @Schema(description = "Liste des articles/services de la commande.", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<ItemRequestDTO> items;

    @Schema(description = "Instructions optionnelles (ex. consignes particulières).", example = "Merci de traiter en urgence.")
    private String instructions;

    /** Client's current UI language (fr/en/nl/de), captured at checkout for the invoice language snapshot. */
    @Schema(description = "Langue d'interface du client au moment de la commande (fr/en/nl/de).", example = "fr")
    private String lang;

    /** If omitted, {@link CheckoutPaymentMode#ONLINE} (Stripe). */
    @Schema(description = "Mode de paiement souhaité: ONLINE (Stripe) ou CASH_ON_SITE.", example = "ONLINE")
    private CheckoutPaymentMode checkoutPaymentMode;

    /** Fulfillment: HOME_DELIVERY (default if absent) or IN_STORE (drop-off/pick-up at the shop; no delivery fee). */
    @Schema(description = "Mode de remise: HOME_DELIVERY (défaut) ou IN_STORE.", example = "HOME_DELIVERY")
    private FulfillmentMode fulfillmentMode;

    /**
     * Express request that service performance start before the end of the 14-day withdrawal period
     * (Book VI, Code de droit économique). Must be {@code true} — an order cannot be placed without it.
     */
    @AssertTrue(message = "Le consentement à l'exécution immédiate du service est requis pour passer commande.")
    @Schema(
            description = "Demande expresse d'exécution avant la fin du délai de rétractation de 14 jours. Doit valoir true.",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "true"
    )
    private boolean immediateExecutionConsent;
}
