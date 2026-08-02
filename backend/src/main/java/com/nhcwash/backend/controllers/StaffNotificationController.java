package com.nhcwash.backend.controllers;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.StaffNotificationListDTO;
import com.nhcwash.backend.services.StaffNotificationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Cloche de notification du back-office.
 *
 * <p>Doublement gardé : par l'URL ({@code /api/employee/**} dans {@code WebSecurityConfig}) et par
 * {@code @PreAuthorize} sur chaque méthode. Un jeton client est refusé par les deux.
 *
 * <p>Aucun endpoint n'accepte d'identifiant d'utilisateur : le destinataire est toujours déduit du JWT,
 * si bien qu'un membre du personnel ne peut ni lire ni modifier les notifications d'un collègue.
 */
@RestController
@RequestMapping("/api/employee/notifications")
@Tag(
        name = "Employé - Notifications",
        description = "Notifications back-office du membre du personnel authentifié (cloche)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class StaffNotificationController {

    private final StaffNotificationService staffNotificationService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_EMPLOYEE')")
    @Operation(
            summary = "Lister mes notifications",
            description = "Retourne mes 15 notifications les plus récentes et mon nombre total de non-lues."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (rôle insuffisant)")
    })
    public ResponseEntity<StaffNotificationListDTO> listMine() {
        return ResponseEntity.ok(staffNotificationService.listForCurrentUser());
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_EMPLOYEE')")
    @Operation(
            summary = "Marquer une notification comme lue",
            description = """
                    Marque MA notification comme lue. Idempotent.
                    Une notification appartenant à un autre membre du personnel (ou un identifiant inconnu)
                    est sans effet : la réponse reste 200 et rien n'est modifié.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Compteur de non-lues après opération"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (rôle insuffisant)")
    })
    public ResponseEntity<Map<String, Long>> markRead(
            @Parameter(description = "Identifiant de la notification.", example = "42", required = true)
            @PathVariable Long id) {
        return ResponseEntity.ok(Map.of("unreadCount", staffNotificationService.markRead(id)));
    }

    @PatchMapping("/read-all")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_EMPLOYEE')")
    @Operation(
            summary = "Tout marquer comme lu",
            description = "Marque toutes MES notifications comme lues. Sans effet sur celles des collègues."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Compteur de non-lues après opération (0)"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (rôle insuffisant)")
    })
    public ResponseEntity<Map<String, Long>> markAllRead() {
        return ResponseEntity.ok(Map.of("unreadCount", staffNotificationService.markAllRead()));
    }
}
