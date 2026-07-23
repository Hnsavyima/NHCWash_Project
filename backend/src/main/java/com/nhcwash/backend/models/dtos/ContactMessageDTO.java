package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Message de contact enregistré (vue back-office).")
public class ContactMessageDTO {

    @Schema(description = "Identifiant du message.", example = "12")
    private Long id;

    @Schema(description = "Nom de l'expéditeur.", example = "Jean Dupont")
    private String name;

    @Schema(description = "Email de l'expéditeur (peut être absent).", example = "jean.dupont@example.com")
    private String email;

    @Schema(description = "Téléphone de l'expéditeur (peut être absent).", example = "+32 470 12 34 56")
    private String phone;

    @Schema(description = "Sujet du message.", example = "Question sur les délais")
    private String subject;

    @Schema(description = "Contenu du message.")
    private String message;

    @Schema(description = "Date de réception (ISO-8601).", example = "2026-07-23T10:00:00")
    private String createdAt;

    @Schema(description = "Vrai si un administrateur a déjà ouvert le message.", example = "false")
    private boolean read;
}
