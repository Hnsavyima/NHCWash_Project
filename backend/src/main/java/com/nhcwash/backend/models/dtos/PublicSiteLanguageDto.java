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
}
