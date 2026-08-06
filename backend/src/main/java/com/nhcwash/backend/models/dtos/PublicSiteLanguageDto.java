package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Langue active disponible pour l'interface publique.")
public class PublicSiteLanguageDto {
    @Schema(description = "Code langue.", example = "fr")
    private String code;
    @Schema(description = "Libellé natif.", example = "Français")
    private String nativeLabel;
    @Schema(
            description = """
                    Vrai pour la langue par défaut du site, celle choisie par l'administrateur dans
                    Multilinguisme. C'est la langue proposée au visiteur qui n'en a pas encore choisi une ;
                    un choix explicite du visiteur reste prioritaire.
                    """,
            example = "true"
    )
    private boolean defaultLanguage;
}
