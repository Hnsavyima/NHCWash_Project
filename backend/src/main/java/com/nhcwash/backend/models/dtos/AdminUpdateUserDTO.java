package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Admin-side account edit. Email and role are intentionally NOT editable here (email is the login
 * identity / JWT subject; role is A5's concern).
 */
@Data
@Schema(description = "Modification d'un compte par un administrateur (nom, téléphone, langue).")
public class AdminUpdateUserDTO {

    @NotBlank
    @Size(max = 100)
    @Schema(description = "Prénom.", example = "Nadia")
    private String firstName;

    @NotBlank
    @Size(max = 100)
    @Schema(description = "Nom.", example = "Sav")
    private String lastName;

    @Size(max = 30)
    @Schema(description = "Téléphone (optionnel, unique s'il est fourni).", example = "+32 470 12 34 56")
    private String phone;

    @Size(max = 8)
    @Schema(description = "Langue préférée (FR/EN/NL/DE).", example = "FR")
    private String preferredLanguage;

    @Size(max = 20)
    @Schema(description = "Sous-rôle employé (RECEPTION / LIVRAISON) — appliqué uniquement aux comptes employé.",
            example = "LIVRAISON")
    private String subRole;
}
