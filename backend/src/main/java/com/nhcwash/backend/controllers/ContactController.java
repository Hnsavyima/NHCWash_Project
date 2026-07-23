package com.nhcwash.backend.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.ContactRequest;
import com.nhcwash.backend.services.ContactService;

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

    private final ContactService contactService;

    @PostMapping
    @Operation(
            summary = "Envoyer un message de contact (public)",
            description = """
                    Permet à un visiteur d'envoyer un message à la blanchisserie via un formulaire public.

                    Cet endpoint est public (sans JWT). Le message est enregistré côté serveur, puis une
                    notification est envoyée à l'administrateur (au mieux). Un échec d'envoi d'e-mail
                    n'empêche pas l'enregistrement.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Message enregistré"),
            @ApiResponse(responseCode = "400", description = "Données invalides (nom/sujet/message manquant, ou ni e-mail ni téléphone)")
    })
    public ResponseEntity<Void> submit(@Valid @RequestBody ContactRequest body) {
        contactService.submit(body);
        return ResponseEntity.ok().build();
    }
}
