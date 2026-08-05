package com.nhcwash.backend.models.dtos;


import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** Partial update for PATCH /api/users/me — only non-null fields are applied. */
@Data
@Schema(description = "Requête de mise à jour partielle du profil utilisateur (PATCH /api/users/me). Les champs non fournis ne sont pas modifiés.")
public class UserPatchDTO {

    @Size(max = 80)
    @Schema(description = "Prénom (optionnel).", example = "Nadia")
    private String firstName;

    @Size(max = 80)
    @Schema(description = "Nom (optionnel).", example = "Sav")
    private String lastName;

    // PAS de @Pattern ici : même raison que dans UserUpdateDTO — l'antériorité se décide au niveau du
    // service, qui seul voit la valeur déjà enregistrée. Voir UserService.resolvePhoneOnUpdate.
    @Size(max = 30)
    @Schema(description = "Téléphone (optionnel, format belge — contrôlé si modifié).", example = "+32 470 12 34 56")
    private String phone;

    @Size(max = 8)
    @Schema(description = "Langue préférée (optionnel).", example = "FR")
    private String preferredLanguage;
}
