package com.nhcwash.backend.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.ClosurePeriodDto;
import com.nhcwash.backend.models.dtos.ClosurePeriodRequest;
import com.nhcwash.backend.services.ClosurePeriodService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/closure-periods")
@Tag(
        name = "Admin - Périodes de fermeture",
        description = "Gestion des périodes de fermeture (congés / jours fériés) suspendant la génération automatique."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminClosurePeriodController {

    private final ClosurePeriodService closurePeriodService;

    @GetMapping
    @Operation(summary = "Lister les périodes de fermeture")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<List<ClosurePeriodDto>> list() {
        return ResponseEntity.ok(closurePeriodService.listAll());
    }

    @PostMapping
    @Operation(summary = "Créer une période de fermeture")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Période créée"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<ClosurePeriodDto> create(@Valid @RequestBody ClosurePeriodRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(closurePeriodService.create(body));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une période de fermeture")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Période supprimée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Période introuvable")
    })
    public ResponseEntity<Void> delete(
            @Parameter(description = "Identifiant de la période.", example = "1", required = true)
            @PathVariable(name = "id") Long id) {
        closurePeriodService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
