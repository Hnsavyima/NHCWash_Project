package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Résultat du seeding de la semaine type.")
public class SeedStandardWeekResultDto {

    @Schema(description = "Nombre de règles récurrentes créées.", example = "44")
    private int rulesCreated;

    @Schema(description = "Nombre de règles ignorées (déjà présentes).", example = "0")
    private int rulesSkipped;

    @Schema(description = "Nombre de créneaux générés à la suite du seeding.", example = "88")
    private int slotsCreated;
}
