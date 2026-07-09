package com.nhcwash.backend.models.dtos;

import java.time.DayOfWeek;
import java.time.LocalTime;

import com.nhcwash.backend.models.enumerations.SlotType;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RecurringSlotTemplateRequest {
    @NotNull
    private DayOfWeek dayOfWeek;
    @NotNull
    private SlotType slotType;
    @NotNull
    private LocalTime startTime;
    @NotNull
    private LocalTime endTime;
    @NotNull
    @Min(1)
    private Integer capacityMax;
    /** Optionnel : par défaut la règle est active à la création. */
    private Boolean active;
}
