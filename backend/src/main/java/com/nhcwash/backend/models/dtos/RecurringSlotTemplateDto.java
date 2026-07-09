package com.nhcwash.backend.models.dtos;

import java.time.DayOfWeek;
import java.time.LocalTime;

import com.nhcwash.backend.models.enumerations.SlotType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Règle récurrente hebdomadaire de génération automatique des créneaux.")
public class RecurringSlotTemplateDto {
    @Schema(description = "Identifiant de la règle.", example = "3")
    private Long id;
    @Schema(description = "Jour de la semaine.", example = "MONDAY")
    private DayOfWeek dayOfWeek;
    @Schema(description = "Type de créneau généré.", example = "PICKUP")
    private SlotType slotType;
    @Schema(description = "Heure de début.", example = "09:00")
    private LocalTime startTime;
    @Schema(description = "Heure de fin.", example = "12:00")
    private LocalTime endTime;
    @Schema(description = "Capacité maximale du créneau généré.", example = "10")
    private Integer capacityMax;
    @Schema(description = "Indique si la règle est active.", example = "true")
    private Boolean active;
}
