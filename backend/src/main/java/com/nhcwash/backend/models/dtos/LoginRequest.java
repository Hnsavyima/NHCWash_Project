package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "Requête de connexion (email + mot de passe).")
public class LoginRequest {
    @NotBlank
    @Email
    @Schema(description = "Adresse email de l'utilisateur.", example = "client@nhcwash.local")
    private String email;

    @NotBlank
    @Schema(description = "Mot de passe de l'utilisateur.", example = "P@ssw0rd!")
    private String password;
}
