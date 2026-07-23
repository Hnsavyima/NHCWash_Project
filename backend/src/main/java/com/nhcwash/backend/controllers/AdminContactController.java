package com.nhcwash.backend.controllers;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.ContactMessageDTO;
import com.nhcwash.backend.services.ContactService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/contacts")
@Tag(
        name = "Admin - Messages de contact",
        description = "Consultation des messages envoyés via le formulaire de contact public."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminContactController {

    private final ContactService contactService;

    @GetMapping
    @Operation(
            summary = "Lister les messages de contact",
            description = "Retourne tous les messages de contact, du plus récent au plus ancien (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<List<ContactMessageDTO>> listContacts() {
        return ResponseEntity.ok(contactService.listMessages());
    }

    @PatchMapping("/{id}/read")
    @Operation(
            summary = "Marquer un message comme lu",
            description = "Marque le message comme lu. Idempotent : ré-appliquer sur un message déjà lu est sans effet."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Message marqué comme lu"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Message introuvable")
    })
    public ResponseEntity<ContactMessageDTO> markRead(@PathVariable Long id) {
        return ResponseEntity.ok(contactService.markRead(id));
    }
}
