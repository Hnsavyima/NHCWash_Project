package com.nhcwash.backend.models.dtos;

import java.time.LocalDateTime;

import com.nhcwash.backend.models.enumerations.SlotType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Créneau horaire disponible pour réservation.")
public class TimeSlotDTO {
    @Schema(description = "Identifiant du créneau.", example = "5")
    private Long id;
    @Schema(description = "Type de créneau.", example = "PICKUP")
    private SlotType slotType;
    @Schema(description = "Début du créneau.")
    private LocalDateTime startAt;
    @Schema(description = "Fin du créneau.")
    private LocalDateTime endAt;
    @Schema(description = "Capacité maximale.", example = "10")
    private Integer capacityMax;
    /** Remaining places (capacity minus non-cancelled bookings). */
    @Schema(description = "Capacité restante.", example = "4")
    private Integer remainingCapacity;
    @Schema(description = "Indique si le créneau est actif.", example = "true")
    private Boolean active;
}
