package com.nhcwash.backend.controllers;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.ServiceActivePatchDTO;
import com.nhcwash.backend.models.dtos.ServiceCategorySummaryDTO;
import com.nhcwash.backend.models.dtos.ServiceDTO;
import com.nhcwash.backend.models.dtos.ServiceUpsertRequest;
import com.nhcwash.backend.repositories.ServiceCategoryRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.services.AdminCatalogService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/services")
@Tag(
        name = "Admin - Services",
        description = "Administration du catalogue de services (CRUD, activation, catégories)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminServiceController {

    private final ServiceRepository serviceRepository;
    private final ServiceCategoryRepository serviceCategoryRepository;
    private final AdminCatalogService adminCatalogService;
    private final DtoConverter dtoConverter;

    @GetMapping("/meta/categories")
    @Operation(
            summary = "Lister les catégories",
            description = "Retourne les catégories de services (back-office)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<List<ServiceCategorySummaryDTO>> listCategories(
            @Parameter(description = "Code de langue pour les libellés.", example = "fr")
            @RequestParam(name = "lang", defaultValue = "fr") String lang) {
        List<ServiceCategorySummaryDTO> body = serviceCategoryRepository.findAll().stream()
                .map(c -> new ServiceCategorySummaryDTO(
                        c.getCategoryId(),
                        com.nhcwash.backend.util.TranslationResolver.resolve(c.getName(), c.getNameTranslations(), lang)))
                .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
                .collect(Collectors.toList());
        return ResponseEntity.ok(body);
    }

    @GetMapping
    @Operation(
            summary = "Lister tous les services (admin)",
            description = "Retourne tous les services (actifs et inactifs) pour l'administration."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<List<ServiceDTO>> listAll(
            @Parameter(description = "Code de langue pour les libellés.", example = "fr")
            @RequestParam(name = "lang", defaultValue = "fr") String lang) {
        List<ServiceDTO> body = serviceRepository.findAll().stream()
                .filter(s -> !s.isHiddenSystemService())
                .map(s -> dtoConverter.toServiceDto(s, lang))
                .collect(Collectors.toList());
        return ResponseEntity.ok(body);
    }

    @PostMapping
    @Operation(
            summary = "Créer un service",
            description = "Crée une nouvelle prestation dans le catalogue (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Service créé"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<ServiceDTO> create(
            @Valid @RequestBody ServiceUpsertRequest dto,
            @Parameter(description = "Code de langue pour les libellés.", example = "fr")
            @RequestParam(name = "lang", defaultValue = "fr") String lang) {
        var created = adminCatalogService.createService(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(dtoConverter.toServiceDto(created, lang));
    }

    @PutMapping("/{id}")
    @Operation(
            summary = "Mettre à jour un service",
            description = "Met à jour une prestation existante (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Service mis à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Service introuvable (à confirmer)")
    })
    public ResponseEntity<ServiceDTO> update(
            @Parameter(description = "Identifiant du service.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @Valid @RequestBody ServiceUpsertRequest dto,
            @Parameter(description = "Code de langue pour les libellés.", example = "fr")
            @RequestParam(name = "lang", defaultValue = "fr") String lang) {
        var updated = adminCatalogService.updateService(id, dto);
        return ResponseEntity.ok(dtoConverter.toServiceDto(updated, lang));
    }

    @PatchMapping("/{id}/active")
    @Operation(
            summary = "Activer ou désactiver un service",
            description = "Active/désactive une prestation du catalogue (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Service mis à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Service introuvable (à confirmer)")
    })
    public ResponseEntity<ServiceDTO> patchActive(
            @Parameter(description = "Identifiant du service.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @Valid @RequestBody ServiceActivePatchDTO dto,
            @Parameter(description = "Code de langue pour les libellés.", example = "fr")
            @RequestParam(name = "lang", defaultValue = "fr") String lang) {
        var updated = adminCatalogService.setServiceActive(id, Boolean.TRUE.equals(dto.getActive()));
        return ResponseEntity.ok(dtoConverter.toServiceDto(updated, lang));
    }
}
