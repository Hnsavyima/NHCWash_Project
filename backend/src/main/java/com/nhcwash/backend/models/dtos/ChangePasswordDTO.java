package com.nhcwash.backend.models.dtos;

import com.nhcwash.backend.models.constants.PasswordRules;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/** Request body for PATCH /api/users/me/password — self-service password change for the authenticated user. */
@Data
@Schema(description = "Requête de changement de mot de passe (PATCH /api/users/me/password).")
public class ChangePasswordDTO {

    @NotBlank
    @Schema(description = "Mot de passe actuel, pour ré-authentifier l'utilisateur.", example = "Ancien@123")
    private String currentPassword;

    @NotBlank
    @Pattern(regexp = PasswordRules.PATTERN, message = PasswordRules.MESSAGE)
    @Schema(description = "Nouveau mot de passe (au moins 8 caractères, un chiffre et un caractère spécial parmi !@#$%^&*).", example = "Nouveau@123")
    private String newPassword;
}
