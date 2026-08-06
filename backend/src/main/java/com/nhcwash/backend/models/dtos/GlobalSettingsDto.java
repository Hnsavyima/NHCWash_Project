package com.nhcwash.backend.models.dtos;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Paramètres globaux publics de la blanchisserie (utilisés par le site).")
public class GlobalSettingsDto {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "Nom commercial.", example = "NHCWash")
    private String companyName;

    @NotBlank
    @Email
    @Size(max = 255)
    @Schema(description = "Email de contact public.", example = "contact@nhcwash.local")
    private String contactEmail;

    @NotBlank
    @Size(max = 80)
    @Schema(description = "Téléphone de contact public.", example = "+32 2 123 45 67")
    private String contactPhone;

    @NotBlank
    @Size(max = 1000)
    @Schema(description = "Adresse (texte) affichée publiquement.", example = "Bruxelles et périphérie, Belgique")
    private String address;

    @NotBlank
    @Size(max = 120)
    @Schema(description = "Numéro TVA.", example = "BE 0000.000.000")
    private String vatNumber;

    @Size(max = 8000)
    @Schema(description = "Horaires d'ouverture (texte libre).", example = "Lundi – vendredi : 9h – 18h")
    private String openingHoursDescription;

    @NotBlank
    @Email
    @Size(max = 255)
    @Schema(description = "Email support.", example = "support@nhcwash.local")
    private String supportEmail;

    @DecimalMin(value = "0.0", inclusive = true)
    @Schema(description = "Montant minimum de commande (null = règle désactivée).", example = "25.00")
    private BigDecimal minimumOrderAmount;

    @DecimalMin(value = "0.0", inclusive = true)
    @Schema(description = "Frais de livraison sous le seuil de gratuité (null = pas de frais).", example = "5.00")
    private BigDecimal deliveryFee;

    @DecimalMin(value = "0.0", inclusive = true)
    @Schema(description = "Seuil de livraison gratuite (null = règle désactivée).", example = "50.00")
    private BigDecimal freeDeliveryThreshold;

    @Schema(
            description = """
                    Autorise le site public à appliquer les textes modifiés dans l'écran Multilinguisme.
                    À false, le site revient aux textes embarqués au chargement suivant, sans redéploiement.
                    Omettre le champ laisse le réglage inchangé.
                    """,
            example = "true"
    )
    private Boolean translationOverridesEnabled;
}
