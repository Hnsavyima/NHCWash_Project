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

import com.nhcwash.backend.models.dtos.ApiKeyListDto;
import com.nhcwash.backend.models.dtos.CreateApiKeyRequest;
import com.nhcwash.backend.models.dtos.CreateApiKeyResponseDto;
import com.nhcwash.backend.services.ApiKeyService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/keys")
@Tag(
        name = "Admin - API Keys",
        description = "Gestion des clés API d'intégration (création, liste, révocation)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminApiController {

    private final ApiKeyService apiKeyService;

    @GetMapping
    @Operation(
            summary = "Lister les clés API",
            description = "Retourne la liste des clés API existantes (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<List<ApiKeyListDto>> listKeys() {
        return ResponseEntity.ok(apiKeyService.listKeys());
    }

    @PostMapping
    @Operation(
            summary = "Créer une clé API",
            description = "Crée une nouvelle clé API et retourne la valeur/metadata selon le DTO de réponse."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Clé créée"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<CreateApiKeyResponseDto> createKey(@Valid @RequestBody CreateApiKeyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(apiKeyService.createKey(request));
    }

    @DeleteMapping("/{id}")
    @Operation(
            summary = "Révoquer une clé API",
            description = "Révoque une clé API existante (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Clé révoquée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Clé introuvable (à confirmer)")
    })
    public ResponseEntity<Void> deleteKey(
            @Parameter(description = "Identifiant de la clé API.", example = "1", required = true)
            @PathVariable(name = "id") Long id) {
        apiKeyService.deleteKey(id);
        return ResponseEntity.noContent().build();
    }
}
