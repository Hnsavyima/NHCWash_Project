package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Résultat d'une exécution de la sauvegarde SQL (mysqldump).")
public class DatabaseBackupResultDto {

    @Schema(description = "Vrai si le dump a été produit et validé.", example = "true")
    private boolean success;

    @Schema(description = "Nom du fichier de dump produit (null en cas d'échec). Le chemin absolu "
            + "n'est volontairement pas exposé.", example = "nhcwash-dump-20260715-030000.sql")
    private String fileName;

    @Schema(description = "Taille du dump en octets.", example = "254877")
    private long sizeBytes;

    @Schema(description = "Durée totale de l'opération en millisecondes.", example = "1840")
    private long durationMs;

    @Schema(description = "Nombre d'anciens dumps supprimés par la rétention.", example = "1")
    private int deletedCount;

    @Schema(description = "Message de diagnostic, actionnable en cas d'échec.",
            example = "Sauvegarde effectuée.")
    private String message;

    public static DatabaseBackupResultDto success(String fileName, long sizeBytes, long durationMs, int deletedCount) {
        return new DatabaseBackupResultDto(true, fileName, sizeBytes, durationMs, deletedCount,
                "Sauvegarde effectuée.");
    }

    public static DatabaseBackupResultDto failure(String message) {
        return new DatabaseBackupResultDto(false, null, 0L, 0L, 0, message);
    }
}
