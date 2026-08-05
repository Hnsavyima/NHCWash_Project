package com.nhcwash.backend.models.dtos;

import com.nhcwash.backend.models.constants.PhoneRules;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Admin-side account creation. Only CLIENT accounts may be created here for now; the optional
 * {@code role} field exists so A5 (employee management) can extend this endpoint. The server rejects
 * any role other than CLIENT. No password is accepted — the account is bootstrapped with a random,
 * unusable password and the user sets their own via the standard reset-token email.
 */
@Data
@Schema(description = "Création d'un compte par un administrateur (client uniquement).")
public class AdminCreateUserDTO {

    @NotBlank
    @Size(max = 100)
    @Schema(description = "Prénom.", example = "Nadia")
    private String firstName;

    @NotBlank
    @Size(max = 100)
    @Schema(description = "Nom.", example = "Sav")
    private String lastName;

    @NotBlank
    @Email
    @Size(max = 255)
    @Schema(description = "Email (unique).", example = "nadia.sav@example.com")
    private String email;

    @NotBlank(message = "{error.phone.required}")
    @Pattern(regexp = PhoneRules.PATTERN, message = "{error.phone.invalid}")
    @Schema(description = "Téléphone (requis, unique) — même règle que l'inscription publique.", example = "+32 470 12 34 56")
    private String phone;

    @Size(max = 8)
    @Schema(description = "Langue préférée (FR/EN/NL/DE). Par défaut FR.", example = "FR")
    private String preferredLanguage;

    @Size(max = 40)
    @Schema(description = "Rôle demandé : CLIENT ou EMPLOYEE (ADMIN refusé).", example = "ROLE_CLIENT")
    private String role;

    @Size(max = 20)
    @Schema(description = "Sous-rôle employé (RECEPTION / LIVRAISON) — requis quand role=EMPLOYEE, ignoré sinon.",
            example = "RECEPTION")
    private String subRole;
}
