package com.nhcwash.backend.controllers;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nhcwash.backend.models.dtos.ChangePasswordDTO;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.PreferredLanguageBody;
import com.nhcwash.backend.models.dtos.UserDTO;
import com.nhcwash.backend.models.dtos.PersonalDataExportDTO;
import com.nhcwash.backend.models.dtos.UserPatchDTO;
import com.nhcwash.backend.models.dtos.UserUpdateDTO;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.FileStorageService;
import com.nhcwash.backend.services.GdprService;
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
@RequestMapping("/api/users")
@Tag(
        name = "Utilisateurs / Profil",
        description = "Gestion du profil du client authentifié (informations, langue, avatar, suppression de compte)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserRepository userRepository;
    private final DtoConverter dtoConverter;
    private final FileStorageService fileStorageService;
    private final GdprService gdprService;

    @GetMapping("/me")
    @Operation(
            summary = "Lire mon profil",
            description = "Retourne les informations du compte associé au JWT fourni (endpoint protégé)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profil retourné avec succès"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<UserDTO> getMe() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> ResponseEntity.ok(dtoConverter.toUserDto(user)))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    @PutMapping("/me")
    @Operation(
            summary = "Mettre à jour mon profil (complet)",
            description = "Met à jour l'ensemble des champs du profil du compte associé au JWT fourni."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profil mis à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<UserDTO> updateMe(@Valid @RequestBody UserUpdateDTO dto) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> ResponseEntity.ok(
                        dtoConverter.toUserDto(userService.updateProfile(user.getUserId(), dto))))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    @PatchMapping("/me")
    @Operation(
            summary = "Mettre à jour mon profil (partiel)",
            description = "Met à jour partiellement le profil du compte associé au JWT fourni (champs optionnels)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profil mis à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<UserDTO> patchMe(@Valid @RequestBody UserPatchDTO dto) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> ResponseEntity.ok(
                        dtoConverter.toUserDto(userService.patchProfile(user.getUserId(), dto))))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    /** Updates only {@code preferredLanguage} (FR, EN, NL, DE) — same persistence as PATCH /me with that field set. */
    @PatchMapping("/me/language")
    @Operation(
            summary = "Mettre à jour ma langue préférée",
            description = "Met à jour uniquement la langue préférée du compte associé au JWT."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Langue mise à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<UserDTO> patchMyLanguage(@Valid @RequestBody PreferredLanguageBody body) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        UserPatchDTO dto = new UserPatchDTO();
        dto.setPreferredLanguage(body.getPreferredLanguage());

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> ResponseEntity.ok(
                        dtoConverter.toUserDto(userService.patchProfile(user.getUserId(), dto))))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    @PatchMapping("/me/password")
    @Operation(
            summary = "Changer mon mot de passe",
            description = "Change le mot de passe du compte authentifié après vérification du mot de passe actuel."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Mot de passe mis à jour"),
            @ApiResponse(responseCode = "400", description = "Mot de passe actuel incorrect ou nouveau mot de passe invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<Void> changeMyPassword(@Valid @RequestBody ChangePasswordDTO dto) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        userService.changeMyPassword(authentication.getName(), dto.getCurrentPassword(), dto.getNewPassword());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Mettre à jour mon avatar",
            description = "Met à jour l'avatar du compte associé au JWT (upload multipart)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Avatar mis à jour"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<UserDTO> patchAvatar(
            @Parameter(description = "Fichier image avatar à associer au compte.", required = true)
            @RequestParam(name = "avatar") MultipartFile avatar
    ) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> {
                    String previous = user.getAvatarUrl();
                    String url = fileStorageService.storeAvatar(avatar);
                    fileStorageService.deleteFile(previous);
                    user.setAvatarUrl(url);
                    userRepository.save(user);
                    return ResponseEntity.ok(dtoConverter.toUserDto(user));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    /** GDPR soft delete for clients only; sends confirmation email and blocks future logins until admin restore. */
    @DeleteMapping("/me")
    @PreAuthorize("hasAnyAuthority('ROLE_CLIENT', 'CLIENT')")
    @Operation(
            summary = "Supprimer mon compte (soft delete)",
            description = "Archive le compte client (suppression logique) selon le flux RGPD. Endpoint protégé."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Compte archivé"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (réservé aux clients)")
    })
    public ResponseEntity<Void> deleteMyAccount() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        userService.softDeleteMyAccountByEmail(authentication.getName());
        return ResponseEntity.noContent().build();
    }

    /** GDPR right of access / portability: downloads all personal data held about the authenticated user as JSON. */
    @GetMapping("/me/export")
    @Operation(
            summary = "Exporter mes données personnelles (RGPD)",
            description = "Retourne, en téléchargement JSON, l'ensemble des données personnelles du compte authentifié "
                    + "(profil, adresses, commandes, rendez-vous, factures)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Export généré"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<PersonalDataExportDTO> exportMyData() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        PersonalDataExportDTO data = gdprService.exportMyData(authentication.getName());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mes-donnees-nhcwash.json\"")
                .body(data);
    }

    @DeleteMapping("/me/avatar")
    @Operation(
            summary = "Supprimer mon avatar",
            description = "Supprime l'avatar associé au compte authentifié."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Avatar supprimé"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<UserDTO> deleteAvatar() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> {
                    fileStorageService.deleteFile(user.getAvatarUrl());
                    user.setAvatarUrl(null);
                    userRepository.save(user);
                    return ResponseEntity.ok(dtoConverter.toUserDto(user));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }
}
