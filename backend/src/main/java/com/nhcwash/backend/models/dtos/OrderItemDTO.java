package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Ligne de commande (service + quantité + prix).")
public class OrderItemDTO {
    /** Legal snapshot label captured at order creation (French articleType). Kept for reference/immutability. */
    @Schema(description = "Libellé figé à la commande (français).", example = "Nettoyage à sec")
    private String serviceName;

    /** Display name resolved live to the requested language via the catalogue translations. */
    @Schema(description = "Nom du service résolu selon la langue demandée.", example = "Dry cleaning")
    private String resolvedServiceName;

    @Schema(description = "Quantité.", example = "2")
    private Integer quantity;

    @Schema(description = "Prix unitaire.", example = "9.99")
    private Double unitPrice;
}