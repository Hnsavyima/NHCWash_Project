package com.nhcwash.backend.models.dtos;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Période de fermeture (congés / jours fériés) durant laquelle aucun créneau n'est généré.")
public class ClosurePeriodDto {
    @Schema(description = "Identifiant de la période.", example = "2")
    private Long id;
    @Schema(description = "Date de début (incluse).", example = "2026-12-24")
    private LocalDate startDate;
    @Schema(description = "Date de fin (incluse).", example = "2026-12-26")
    private LocalDate endDate;
    @Schema(description = "Motif (facultatif).", example = "Congés de fin d'année")
    private String reason;
}
