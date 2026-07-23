package com.nhcwash.backend.controllers;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.ContactRequest;
import com.nhcwash.backend.services.MailService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/contact")
@Tag(
        name = "Contact",
        description = "Endpoint public fonctionnel (pas Open Data) pour envoyer un message via le formulaire de contact."
)
@RequiredArgsConstructor
public class ContactController {

    private final MailService mailService;

    @Value("${app.admin.email:}")
    private String adminEmail;

    /** Used when {@code app.admin.email} is blank so dev SMTP can still receive contact mail. */
    @Value("${spring.mail.username:}")
    private String smtpUsername;

    @PostMapping
    @Operation(
            summary = "Envoyer un message de contact (public)",
            description = """
                    Permet à un visiteur d'envoyer un message à la blanchisserie via un formulaire public.

                    Cet endpoint est public (sans JWT). Il ne retourne pas de données, uniquement un statut HTTP.
                    En cas de configuration SMTP/admin manquante, l'API peut répondre avec une erreur de service.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Message accepté/traité"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "503", description = "Service indisponible (ex. email admin non configuré)")
    })
    public ResponseEntity<Void> submit(@Valid @RequestBody ContactRequest body) {
        String admin = adminEmail != null ? adminEmail.trim() : "";
        if (admin.isBlank() && smtpUsername != null && !smtpUsername.isBlank()) {
            admin = smtpUsername.trim();
        }
        if (admin.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Formulaire de contact indisponible : adresse administrateur non configurée");
        }
        mailService.sendContactInquiry(admin, body);
        return ResponseEntity.ok().build();
    }
}
