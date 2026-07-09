package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "Paramètres de la génération automatique des créneaux.")
public class SlotGenerationSettingsDto {
    @NotNull
    @Schema(description = "Active la génération automatique quotidienne.", example = "true")
    private Boolean autoGenerationEnabled;

    @NotNull
    @Min(1)
    @Max(365)
    @Schema(description = "Nombre de jours à générer à l'avance.", example = "14")
    private Integer slotGenerationHorizonDays;
}
