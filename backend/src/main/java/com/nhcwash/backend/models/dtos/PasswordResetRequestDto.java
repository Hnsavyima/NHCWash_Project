package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "Requête de demande de réinitialisation de mot de passe.")
public class PasswordResetRequestDto {

    @NotBlank
    @Email
    @Schema(description = "Adresse email du compte à réinitialiser.", example = "client@nhcwash.local")
    private String email;
}
