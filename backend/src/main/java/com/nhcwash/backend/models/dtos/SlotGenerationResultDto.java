package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Résultat d'une exécution de la génération automatique des créneaux.")
public class SlotGenerationResultDto {

    @Schema(description = "Vrai si la génération a été ignorée (automatisation désactivée).", example = "false")
    private boolean skipped;

    @Schema(description = "Nombre de créneaux créés lors de cette exécution.", example = "6")
    private int created;

    public static SlotGenerationResultDto skipped() {
        return new SlotGenerationResultDto(true, 0);
    }

    public static SlotGenerationResultDto of(int created) {
        return new SlotGenerationResultDto(false, created);
    }
}
