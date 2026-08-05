package com.nhcwash.backend.models.dtos;


import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Requête de mise à jour complète du profil utilisateur (PUT /api/users/me).")
public class UserUpdateDTO {

    @NotBlank
    @Size(max = 80)
    @Schema(description = "Prénom.", example = "Nadia")
    private String firstName;

    @NotBlank
    @Size(max = 80)
    @Schema(description = "Nom.", example = "Sav")
    private String lastName;

    // PAS de @Pattern ici, délibérément. La validation Bean s'exécute avant le corps du contrôleur :
    // une annotation refuserait un numéro hérité invalide AVANT que UserService.resolvePhoneOnUpdate
    // ait pu constater qu'il n'a pas changé, rendant l'antériorité inatteignable et bloquant un client
    // qui ne modifie que son prénom. Le format est donc contrôlé côté service, uniquement quand la
    // valeur change réellement. Les DTO de CRÉATION gardent l'annotation : aucune valeur antérieure.
    @Size(max = 30)
    @Schema(description = "Numéro de téléphone (optionnel, format belge — contrôlé si modifié).", example = "+32 470 12 34 56")
    private String phone;

    @Size(max = 8)
    @Schema(description = "Langue préférée (FR, EN, NL, DE).", example = "FR")
    private String preferredLanguage;
}
