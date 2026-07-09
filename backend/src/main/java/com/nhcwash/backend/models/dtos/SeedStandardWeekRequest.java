package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
@Schema(description = "Paramètres facultatifs du seeding de la semaine type.")
public class SeedStandardWeekRequest {

    @Min(1)
    @Max(1000)
    @Schema(description = "Capacité maximale appliquée aux règles créées.", example = "8")
    private Integer capacityMax = 8;

    @Schema(description = "Lance la génération des créneaux après le seeding.", example = "true")
    private Boolean alsoGenerate = Boolean.TRUE;
}
