package com.nhcwash.backend.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.SlotGenerationResultDto;
import com.nhcwash.backend.models.dtos.SlotGenerationSettingsDto;
import com.nhcwash.backend.models.dtos.TimeSlotBatchRequest;
import com.nhcwash.backend.models.dtos.TimeSlotDTO;
import com.nhcwash.backend.models.dtos.TimeSlotDeleteResultDTO;
import com.nhcwash.backend.models.dtos.TimeSlotUpdateRequest;
import com.nhcwash.backend.services.AdminTimeSlotService;
import com.nhcwash.backend.services.GlobalSettingsService;
import com.nhcwash.backend.services.TimeSlotAutoGenerationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/timeslots")
@Tag(
        name = "Admin - Créneaux",
        description = "Administration des créneaux (liste complète, génération par lot, mise à jour, suppression)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminTimeSlotController {

    private final AdminTimeSlotService adminTimeSlotService;
    private final TimeSlotAutoGenerationService timeSlotAutoGenerationService;
    private final GlobalSettingsService globalSettingsService;

    @GetMapping
    @Operation(
            summary = "Lister tous les créneaux",
            description = "Retourne la liste complète des créneaux (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<List<TimeSlotDTO>> listAll() {
        return ResponseEntity.ok(adminTimeSlotService.listAllOrderedByStart());
    }

    @PostMapping("/batch")
    @Operation(
            summary = "Générer des créneaux par lot",
            description = "Génère des créneaux sur une période à partir d'une requête (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Créneaux générés"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<List<TimeSlotDTO>> generateBatch(@Valid @RequestBody TimeSlotBatchRequest body) {
        List<TimeSlotDTO> created = adminTimeSlotService.generateBatch(body);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/generate-now")
    @Operation(
            summary = "Déclencher la génération automatique maintenant",
            description = "Exécute immédiatement la même logique que le job planifié (règles récurrentes + horizon + fermetures). Idempotent : aucun doublon."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Génération exécutée (nombre de créneaux créés retourné)"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<SlotGenerationResultDto> generateNow() {
        return ResponseEntity.ok(timeSlotAutoGenerationService.generate());
    }

    @GetMapping("/settings")
    @Operation(
            summary = "Lire les paramètres de génération automatique",
            description = "Retourne l'état de l'automatisation et l'horizon (en jours)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paramètres retournés"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<SlotGenerationSettingsDto> getGenerationSettings() {
        return ResponseEntity.ok(globalSettingsService.getSlotGenerationSettingsDto());
    }

    @PutMapping("/settings")
    @Operation(
            summary = "Mettre à jour les paramètres de génération automatique",
            description = "Active/désactive l'automatisation et définit l'horizon (en jours)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paramètres mis à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<SlotGenerationSettingsDto> updateGenerationSettings(
            @Valid @RequestBody SlotGenerationSettingsDto body) {
        return ResponseEntity.ok(globalSettingsService.updateSlotGenerationSettings(body));
    }

    @PutMapping("/{id}")
    @Operation(
            summary = "Mettre à jour un créneau",
            description = "Met à jour un créneau existant (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Créneau mis à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Créneau introuvable (à confirmer)")
    })
    public ResponseEntity<TimeSlotDTO> update(
            @Parameter(description = "Identifiant du créneau.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @Valid @RequestBody TimeSlotUpdateRequest body) {
        return ResponseEntity.ok(adminTimeSlotService.update(id, body));
    }

    @DeleteMapping("/{id}")
    @Operation(
            summary = "Supprimer ou désactiver un créneau",
            description = "Supprime ou désactive un créneau (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Créneau supprimé/désactivé"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Créneau introuvable (à confirmer)")
    })
    public ResponseEntity<TimeSlotDeleteResultDTO> delete(
            @Parameter(description = "Identifiant du créneau.", example = "1", required = true)
            @PathVariable(name = "id") Long id) {
        return ResponseEntity.ok(adminTimeSlotService.deleteOrDeactivate(id));
    }
}
