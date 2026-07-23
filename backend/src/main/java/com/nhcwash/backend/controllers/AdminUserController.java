package com.nhcwash.backend.controllers;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.AdminCreateUserDTO;
import com.nhcwash.backend.models.dtos.AdminUpdateUserDTO;
import com.nhcwash.backend.models.dtos.AdminUserListDTO;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.UserActivePatchDTO;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/users")
@Tag(
        name = "Admin - Utilisateurs",
        description = "Administration des comptes (liste, activation/désactivation, archivage, restauration)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserRepository userRepository;
    private final UserService userService;
    private final DtoConverter dtoConverter;

    @GetMapping
    @Operation(
            summary = "Lister les utilisateurs",
            description = "Retourne la liste des comptes utilisateurs (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<List<AdminUserListDTO>> listUsers() {
        Long actorId = currentUserId();
        List<AdminUserListDTO> body = userRepository.findAll().stream()
                .sorted(Comparator.comparing(User::getUserId))
                .filter(u -> actorId == null || !u.getUserId().equals(actorId))
                .map(dtoConverter::toAdminUserListDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(body);
    }

    @PatchMapping("/{id}/active")
    @Operation(
            summary = "Activer ou désactiver un utilisateur",
            description = "Active/désactive un compte et peut enregistrer une raison (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Utilisateur mis à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable (à confirmer)")
    })
    public ResponseEntity<AdminUserListDTO> patchActive(
            @Parameter(description = "Identifiant utilisateur.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @Valid @RequestBody UserActivePatchDTO dto) {
        User updated = userService.setUserActive(id, Boolean.TRUE.equals(dto.getActive()), currentUserId(),
                dto.getReason());
        return ResponseEntity.ok(dtoConverter.toAdminUserListDto(updated));
    }

    @DeleteMapping("/{id}")
    @Operation(
            summary = "Archiver un utilisateur (soft delete)",
            description = "Archive un compte utilisateur (suppression logique) (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Utilisateur archivé"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable (à confirmer)")
    })
    public ResponseEntity<AdminUserListDTO> softDelete(
            @Parameter(description = "Identifiant utilisateur.", example = "1", required = true)
            @PathVariable(name = "id") Long id) {
        Long actorId = currentUserId();
        User updated = userService.softDeleteUser(id, actorId);
        return ResponseEntity.ok(dtoConverter.toAdminUserListDto(updated));
    }

    @PostMapping("/{id}/restore")
    @Operation(
            summary = "Restaurer un compte archivé",
            description = "Restaure un compte précédemment archivé (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Utilisateur restauré"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable (à confirmer)")
    })
    public ResponseEntity<AdminUserListDTO> restore(
            @Parameter(description = "Identifiant utilisateur.", example = "1", required = true)
            @PathVariable(name = "id") Long id) {
        User updated = userService.restoreUser(id);
        return ResponseEntity.ok(dtoConverter.toAdminUserListDto(updated));
    }

    @PostMapping
    @Operation(
            summary = "Créer un compte (client ou employé)",
            description = "Crée un compte CLIENT ou EMPLOYEE (sous-rôle requis pour un employé) et envoie un email "
                    + "d'initialisation de mot de passe (admin). Aucun mot de passe n'est saisi ni renvoyé."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Compte créé"),
            @ApiResponse(responseCode = "400", description = "Données invalides, rôle non autorisé ou sous-rôle manquant"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "409", description = "Email ou téléphone déjà utilisé")
    })
    public ResponseEntity<AdminUserListDTO> createUser(@Valid @RequestBody AdminCreateUserDTO dto) {
        User created = userService.createUserByAdmin(dto);
        return ResponseEntity.ok(dtoConverter.toAdminUserListDto(created));
    }

    @PatchMapping("/{id}")
    @Operation(
            summary = "Modifier un compte",
            description = "Met à jour le prénom, le nom, le téléphone et la langue (admin). "
                    + "L'email et le rôle ne sont pas modifiables ici."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Compte mis à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable"),
            @ApiResponse(responseCode = "409", description = "Téléphone déjà utilisé")
    })
    public ResponseEntity<AdminUserListDTO> updateUser(
            @Parameter(description = "Identifiant utilisateur.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @Valid @RequestBody AdminUpdateUserDTO dto) {
        User updated = userService.adminUpdateUser(id, dto);
        return ResponseEntity.ok(dtoConverter.toAdminUserListDto(updated));
    }

    @PostMapping("/{id}/reset-password")
    @Operation(
            summary = "Réinitialiser le mot de passe d'un utilisateur",
            description = "Envoie un email de réinitialisation à l'utilisateur (admin). "
                    + "Aucun mot de passe n'est saisi ni renvoyé. Réutilise le mécanisme de jeton existant."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Email de réinitialisation déclenché"),
            @ApiResponse(responseCode = "400", description = "Action non autorisée (compte propre)"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<Void> resetPassword(
            @Parameter(description = "Identifiant utilisateur.", example = "1", required = true)
            @PathVariable(name = "id") Long id) {
        userService.adminResetPassword(id, currentUserId());
        return ResponseEntity.noContent().build();
    }

    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            return null;
        }
        return userRepository.findByEmail(auth.getName()).map(User::getUserId).orElse(null);
    }
}
