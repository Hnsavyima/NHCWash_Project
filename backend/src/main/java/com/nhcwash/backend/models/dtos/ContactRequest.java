package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Requête du formulaire de contact (endpoint public).")
public class ContactRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "Nom de l'expéditeur.", example = "Jean Dupont")
    private String name;

    @Email
    @Size(max = 254)
    @Schema(description = "Email de l'expéditeur (optionnel si un téléphone est fourni).", example = "jean.dupont@example.com")
    private String email;

    @Size(max = 40)
    @Schema(description = "Téléphone de l'expéditeur (optionnel si un email est fourni).", example = "+32 470 12 34 56")
    private String phone;

    @NotBlank
    @Size(max = 200)
    @Schema(description = "Sujet du message.", example = "Question sur les délais de livraison")
    private String subject;

    @NotBlank
    @Size(max = 8000)
    @Schema(description = "Contenu du message.", example = "Bonjour, pouvez-vous me confirmer vos délais pour une commande urgente ?")
    private String message;
}
