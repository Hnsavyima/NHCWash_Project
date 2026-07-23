package com.nhcwash.backend.models.dtos;

import java.time.LocalDateTime;

import com.nhcwash.backend.models.enumerations.AppointmentStatus;
import com.nhcwash.backend.models.enumerations.AppointmentType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Rendez-vous associé à une commande (réservation, suivi).")
public class AppointmentDTO {
    @Schema(description = "Identifiant du rendez-vous.", example = "1")
    private Long id;
    @Schema(description = "Identifiant de la commande associée.", example = "18")
    private Long orderId;
    @Schema(description = "Identifiant du créneau choisi.", example = "5")
    private Long timeSlotId;
    @Schema(description = "Identifiant de l'adresse de livraison.", example = "3")
    private Long addressId;
    @Schema(description = "Type de rendez-vous.", example = "PICKUP")
    private AppointmentType appointmentType;
    @Schema(description = "Statut du rendez-vous.", example = "BOOKED")
    private AppointmentStatus status;
    @Schema(description = "Date de création.")
    private LocalDateTime createdAt;
    @Schema(description = "Date de dernière mise à jour.")
    private LocalDateTime updatedAt;
}
