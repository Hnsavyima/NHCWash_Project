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

import com.nhcwash.backend.models.dtos.RecurringSlotTemplateDto;
import com.nhcwash.backend.models.dtos.RecurringSlotTemplateRequest;
import com.nhcwash.backend.models.dtos.SeedStandardWeekRequest;
import com.nhcwash.backend.models.dtos.SeedStandardWeekResultDto;
import com.nhcwash.backend.services.SlotTemplateService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/slot-templates")
@Tag(
        name = "Admin - Règles récurrentes",
        description = "Gestion des règles récurrentes de génération automatique des créneaux."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminSlotTemplateController {

    private final SlotTemplateService slotTemplateService;

    @GetMapping
    @Operation(summary = "Lister les règles récurrentes")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<List<RecurringSlotTemplateDto>> list() {
        return ResponseEntity.ok(slotTemplateService.listAll());
    }

    @PostMapping
    @Operation(summary = "Créer une règle récurrente")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Règle créée"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<RecurringSlotTemplateDto> create(@Valid @RequestBody RecurringSlotTemplateRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(slotTemplateService.create(body));
    }

    @PostMapping("/seed-standard-week")
    @Operation(
            summary = "Générer la semaine type (lun–sam)",
            description = "Crée idempotemment la grille standard de règles (lun–ven journée, samedi matin) pour PICKUP et DELIVERY, puis génère les créneaux. Idempotent : aucun doublon."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Semaine type traitée (règles créées/ignorées + créneaux générés)"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<SeedStandardWeekResultDto> seedStandardWeek(
            @Valid @RequestBody(required = false) SeedStandardWeekRequest body) {
        return ResponseEntity.ok(slotTemplateService.seedStandardWeek(body));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour une règle récurrente")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Règle mise à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Règle introuvable")
    })
    public ResponseEntity<RecurringSlotTemplateDto> update(
            @Parameter(description = "Identifiant de la règle.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @Valid @RequestBody RecurringSlotTemplateRequest body) {
        return ResponseEntity.ok(slotTemplateService.update(id, body));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une règle récurrente")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Règle supprimée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Règle introuvable")
    })
    public ResponseEntity<Void> delete(
            @Parameter(description = "Identifiant de la règle.", example = "1", required = true)
            @PathVariable(name = "id") Long id) {
        slotTemplateService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
