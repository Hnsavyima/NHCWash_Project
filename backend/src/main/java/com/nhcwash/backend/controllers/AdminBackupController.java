package com.nhcwash.backend.controllers;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.DatabaseBackupResultDto;
import com.nhcwash.backend.services.BackupExportService;
import com.nhcwash.backend.services.DatabaseBackupService;

import io.swagger.v3.oas.annotations.Parameter;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/backup")
@Tag(
        name = "Admin - Backup",
        description = "Export/sauvegarde des données (administration)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminBackupController {

    private final BackupExportService backupExportService;
    private final DatabaseBackupService databaseBackupService;

    @GetMapping("/export")
    @Operation(
            summary = "Exporter les données en JSON",
            description = "Exporte les données dans un format JSON portable (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Export généré"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<byte[]> exportJson() throws Exception {
        byte[] body = backupExportService.exportPortableJson();
        String filename = "nhcwash-export-" + LocalDate.now() + ".json";
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Restaurer une sauvegarde JSON",
            description = "Restaure les paramètres globaux et le catalogue de services depuis un fichier "
                    + "d'export nhcwash-backup-v1. Les utilisateurs et commandes ne sont pas restaurés."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Restauration effectuée (résumé retourné)"),
            @ApiResponse(responseCode = "400", description = "Fichier manquant ou format invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<Map<String, Object>> importJson(
            @Parameter(description = "Fichier de sauvegarde JSON (nhcwash-backup-v1).", required = true)
            @RequestParam(name = "file") MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Aucun fichier fourni");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lecture du fichier impossible");
        }
        return ResponseEntity.ok(backupExportService.importPortableJson(bytes));
    }

    @PostMapping("/dump-now")
    @Operation(
            summary = "Déclencher une sauvegarde SQL maintenant",
            description = "Exécute immédiatement la même logique que le job planifié : mysqldump vers un "
                    + "fichier horodaté, puis rétention des N dumps les plus récents. En cas d'échec, "
                    + "renvoie 200 avec success=false et un message de diagnostic."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Exécution terminée (voir success et message)"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<DatabaseBackupResultDto> dumpNow() {
        return ResponseEntity.ok(databaseBackupService.run());
    }
}
