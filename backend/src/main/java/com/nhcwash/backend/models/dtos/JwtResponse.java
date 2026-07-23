package com.nhcwash.backend.models.dtos;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Réponse de connexion contenant le JWT et des informations de session (rôles, langue).")
public class JwtResponse {
    @Schema(description = "Jeton JWT à fournir ensuite dans l'en-tête Authorization.", example = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...")
    private String token;

    @Schema(description = "Email du compte authentifié.", example = "client@nhcwash.local")
    private String email;

    @Schema(description = "Rôles/authorities associés au compte.", example = "[\"ROLE_CLIENT\"]")
    private List<String> roles;
    /**
     * User's persisted UI locale from the database (normalized to FR, EN, or NL).
     * Frontend maps this to i18n (fr / en / nl) immediately after login.
     */
    @Schema(description = "Langue préférée persistée (ex. FR, EN, NL, DE).", example = "FR")
    private String preferredLanguage;
}
