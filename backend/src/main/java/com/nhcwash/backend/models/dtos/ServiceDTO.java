package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Service/prestation du catalogue (public ou admin).")
public class ServiceDTO {
    @Schema(description = "Identifiant du service.", example = "1")
    private Long id;

    @Schema(description = "Nom du service (selon la langue demandée).", example = "Nettoyage à sec")
    private String name;

    /** Immutable French base name (never language-resolved). Lets the client pick a meaningful,
     * language-stable service icon by keyword-matching the stored French name. */
    @Schema(description = "Nom de base en français (non traduit) — utilisé pour un affichage stable côté client.", example = "Nettoyage à sec — costume 2 pcs")
    private String baseName;

    @Schema(description = "Description du service (selon la langue demandée).", example = "Nettoyage professionnel de vêtements délicats.")
    private String description;

    @Schema(description = "Prix unitaire du service.", example = "9.99")
    private Double price;
    /** Whether the service is offered on the public catalogue. */
    @Schema(description = "Indique si le service est actif sur le catalogue public.", example = "true")
    private Boolean active;
    /** Admin catalogue: owning category. */
    @Schema(description = "Identifiant de la catégorie (admin).", example = "2")
    private Long categoryId;
    /** Estimated turnaround in hours (optional display / forms). */
    @Schema(description = "Délai estimé (heures) (optionnel).", example = "48")
    private Integer estimatedDelayHours;

    /** Billing unit: PER_KG, PER_ITEM or FLAT. */
    @Schema(description = "Mode de facturation : PER_KG, PER_ITEM ou FLAT.", example = "PER_KG")
    private String pricingUnit;

    /** Minimum orderable quantity (e.g. 6 kg); null = no minimum. */
    @Schema(description = "Quantité minimale commandable (null = aucun minimum).", example = "6")
    private Integer minQuantity;

    /** Stable service identifier (e.g. EXPRESS_24H) — read-only; lets the client mirror scheduling rules. */
    @Schema(description = "Identifiant système du service (ex. EXPRESS_24H).", example = "EXPRESS_24H")
    private String systemCode;

    /** Per-language name overrides (admin edit form). French base stays in {@link #name}. */
    @Schema(description = "Traductions du nom par langue (ex. {\"en\":\"..\"}).")
    private java.util.Map<String, String> nameTranslations;

    /** Per-language description overrides (admin edit form). */
    @Schema(description = "Traductions de la description par langue.")
    private java.util.Map<String, String> descriptionTranslations;
}
