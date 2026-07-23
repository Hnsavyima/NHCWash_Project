package com.nhcwash.backend.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.AppointmentRescheduleDTO;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.StaffPlanningAppointmentDTO;
import com.nhcwash.backend.services.AppointmentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/employee/appointments")
@Tag(
        name = "Employé - Planning",
        description = "Actions staff sur les rendez-vous (replanification) pour les rôles employé/admin."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class StaffAppointmentController {

    private final AppointmentService appointmentService;
    private final DtoConverter dtoConverter;

    @PatchMapping("/{id}/reschedule")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_EMPLOYEE')")
    @Operation(
            summary = "Replanifier un rendez-vous (staff)",
            description = "Permet à un employé/admin de replanifier un rendez-vous (date + créneau)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rendez-vous replanifié"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (rôle insuffisant)"),
            @ApiResponse(responseCode = "404", description = "Rendez-vous ou créneau introuvable (à confirmer)")
    })
    public ResponseEntity<StaffPlanningAppointmentDTO> reschedule(
            @Parameter(description = "Identifiant du rendez-vous.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @Valid @RequestBody AppointmentRescheduleDTO body) {
        var updated = appointmentService.rescheduleForStaff(id, body.getNewDate(), body.getNewTimeSlotId());
        return ResponseEntity.ok(dtoConverter.toStaffPlanningAppointmentDto(updated));
    }
}
