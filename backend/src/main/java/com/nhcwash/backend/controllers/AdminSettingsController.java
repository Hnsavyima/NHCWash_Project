package com.nhcwash.backend.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.GlobalSettingsDto;
import com.nhcwash.backend.services.GlobalSettingsService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/settings")
@Tag(
        name = "Admin - Paramètres",
        description = "Administration des paramètres globaux de l'application."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminSettingsController {

    private final GlobalSettingsService globalSettingsService;

    @GetMapping
    @Operation(
            summary = "Lire les paramètres globaux",
            description = "Retourne les paramètres globaux de l'application (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paramètres retournés"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<GlobalSettingsDto> getSettings() {
        return ResponseEntity.ok(globalSettingsService.getSettingsDto());
    }

    @PutMapping
    @Operation(
            summary = "Mettre à jour les paramètres globaux",
            description = "Met à jour les paramètres globaux de l'application (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paramètres mis à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<GlobalSettingsDto> updateSettings(@Valid @RequestBody GlobalSettingsDto dto) {
        return ResponseEntity.ok(globalSettingsService.updateSettings(dto));
    }
}
