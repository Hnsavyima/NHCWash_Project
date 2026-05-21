package com.nhcwash.backend.controllers;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.StaffPlanningAppointmentDTO;
import com.nhcwash.backend.services.AppointmentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/employee/planning")
@Tag(
        name = "Employé - Planning",
        description = "Vue planning des rendez-vous (rôles employé/admin)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class StaffPlanningController {

    private final AppointmentService appointmentService;
    private final DtoConverter dtoConverter;

    @GetMapping("/appointments")
    @Operation(
            summary = "Lister les rendez-vous (planning staff)",
            description = "Retourne les rendez-vous nécessaires à l'affichage du planning back-office (employé/admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (rôle insuffisant)")
    })
    public ResponseEntity<List<StaffPlanningAppointmentDTO>> listAppointments() {
        List<StaffPlanningAppointmentDTO> body = appointmentService.listAllForStaffPlanning().stream()
                .map(dtoConverter::toStaffPlanningAppointmentDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(body);
    }
}
