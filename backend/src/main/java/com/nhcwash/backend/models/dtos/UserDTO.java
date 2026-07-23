package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.util.Set;

@Data
@Schema(description = "Représentation du profil utilisateur retournée par l'API.")
public class UserDTO {
    @Schema(description = "Identifiant utilisateur.", example = "1")
    private Long id;

    @Schema(description = "Adresse email.", example = "client@nhcwash.local")
    private String email;

    @Schema(description = "Prénom.", example = "Nadia")
    private String firstName;

    @Schema(description = "Nom.", example = "Sav")
    private String lastName;

    @Schema(description = "Numéro de téléphone.", example = "+32 470 12 34 56")
    private String phone;
    /** Persisted locale for UI and emails: FR, EN, NL, DE */
    @Schema(description = "Langue préférée persistée (FR, EN, NL, DE).", example = "FR")
    private String preferredLanguage;

    @Schema(description = "URL de l'avatar (si défini).", example = "/uploads/avatars/abc123.jpg")
    private String avatarUrl;

    @Schema(description = "Rôles associés au compte.", example = "[\"ROLE_CLIENT\"]")
    private Set<String> roles; // On ne renvoie que les noms des rôles

    /** EMPLOYEE sub-role (RECEPTION / LIVRAISON); null for clients and admins. */
    private String subRole;

    /** Consent timestamps (ISO-8601); null for accounts created before the consent feature. */
    private String termsAcceptedAt;
    private String privacyPolicyAcceptedAt;
}
