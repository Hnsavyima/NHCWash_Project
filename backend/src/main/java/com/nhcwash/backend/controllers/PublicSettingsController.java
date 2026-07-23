package com.nhcwash.backend.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.GlobalSettingsDto;
import com.nhcwash.backend.services.GlobalSettingsService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/public/settings")
@Tag(
        name = "Paramètres publics",
        description = "Paramètres globaux publics affichables sur le site (Open Data / données publiques)."
)
@RequiredArgsConstructor
public class PublicSettingsController {

    private final GlobalSettingsService globalSettingsService;

    @GetMapping
    @Operation(
            summary = "Lire les paramètres publics (public)",
            description = """
                    Retourne les informations publiques configurables de la blanchisserie (ex. informations de contact,
                    horaires, etc.) destinées à être affichées sur le site.

                    Cet endpoint est public (sans JWT). Il ne doit pas exposer de secrets.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paramètres publics retournés avec succès")
    })
    public ResponseEntity<GlobalSettingsDto> getPublicSettings() {
        return ResponseEntity.ok(globalSettingsService.getSettingsDto());
    }
}
