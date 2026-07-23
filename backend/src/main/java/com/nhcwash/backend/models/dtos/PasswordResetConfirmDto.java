package com.nhcwash.backend.models.dtos;

import com.nhcwash.backend.models.constants.PasswordRules;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Requête de confirmation de réinitialisation de mot de passe (token + nouveau mot de passe).")
public class PasswordResetConfirmDto {

    @NotBlank
    @Schema(description = "Token de réinitialisation reçu par email.", example = "c0f6d9c0-1c2b-4d7a-9b7a-1234567890ab")
    private String token;

    @NotBlank
    @Size(max = 128)
    @Pattern(regexp = PasswordRules.PATTERN, message = PasswordRules.MESSAGE)
    @Schema(description = "Nouveau mot de passe (contraintes définies côté backend).", example = "NewP@ssw0rd!")
    private String newPassword;
}
