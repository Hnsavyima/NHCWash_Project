package com.nhcwash.backend.controllers;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.TimeSlotDTO;
import com.nhcwash.backend.models.enumerations.SlotType;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.TimeSlotService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/timeslots")
@Tag(
        name = "Créneaux",
        description = "Consultation des créneaux disponibles pour réservation (JWT requis dans l'implémentation actuelle)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class TimeSlotController {

    private final TimeSlotService timeSlotService;
    private final UserRepository userRepository;

    @GetMapping
    @Operation(
            summary = "Lister les créneaux actifs",
            description = """
                    Retourne les créneaux actifs, optionnellement filtrés par type et/ou par date.

                    Remarque: dans l'implémentation actuelle, cet endpoint vérifie la présence d'un utilisateur
                    authentifié (JWT requis).
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste des créneaux retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<List<TimeSlotDTO>> listSlots(
            @Parameter(
                    description = "Type de créneau (optionnel).",
                    example = "PICKUP"
            )
            @RequestParam(name = "type", required = false) SlotType type,
            @Parameter(
                    description = "Date au format ISO (YYYY-MM-DD) pour filtrer les créneaux d'une journée (optionnel).",
                    example = "2026-05-07"
            )
            @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        if (userRepository.findByEmail(email).isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        List<TimeSlotDTO> body = date != null
                ? timeSlotService.listActiveSlotsForDate(date, Optional.ofNullable(type))
                : timeSlotService.listActiveSlots(Optional.ofNullable(type));
        return ResponseEntity.ok(body);
    }
}
