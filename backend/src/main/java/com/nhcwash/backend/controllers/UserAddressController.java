package com.nhcwash.backend.controllers;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.UserAddressDTO;
import com.nhcwash.backend.models.dtos.UserAddressRequestDTO;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.UserAddressService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/addresses")
@Tag(
        name = "Adresses",
        description = "Gestion des adresses de livraison du client authentifié (JWT requis)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class UserAddressController {

    private final UserAddressService userAddressService;
    private final UserRepository userRepository;
    private final DtoConverter dtoConverter;

    @GetMapping
    @Operation(
            summary = "Lister mes adresses",
            description = "Retourne la liste des adresses de livraison du client authentifié."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<List<UserAddressDTO>> listAddresses() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> {
                    List<UserAddressDTO> body = userAddressService.listAddressesForUser(user.getUserId()).stream()
                            .map(dtoConverter::toUserAddressDto)
                            .collect(Collectors.toList());
                    return ResponseEntity.ok(body);
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    @PostMapping
    @Operation(
            summary = "Créer une adresse",
            description = "Crée une nouvelle adresse de livraison pour le client authentifié."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Adresse créée"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<UserAddressDTO> createAddress(@Valid @RequestBody UserAddressRequestDTO dto) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(dtoConverter.toUserAddressDto(
                                userAddressService.createAddress(user.getUserId(), dto))))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    @DeleteMapping("/{id}")
    @Operation(
            summary = "Supprimer une adresse",
            description = "Supprime une adresse appartenant au client authentifié."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Adresse supprimée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Adresse ou utilisateur introuvable")
    })
    public ResponseEntity<Void> deleteAddress(
            @Parameter(description = "Identifiant de l'adresse.", example = "1", required = true)
            @PathVariable(name = "id") Long id
    ) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        var userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        userAddressService.deleteAddress(id, userOpt.get().getUserId());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/default")
    @Operation(
            summary = "Définir une adresse par défaut",
            description = "Définit l'adresse fournie comme adresse par défaut du client authentifié."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Adresse par défaut mise à jour"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Adresse ou utilisateur introuvable")
    })
    public ResponseEntity<UserAddressDTO> setDefault(
            @Parameter(description = "Identifiant de l'adresse.", example = "1", required = true)
            @PathVariable(name = "id") Long id
    ) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> ResponseEntity.ok(dtoConverter.toUserAddressDto(
                        userAddressService.setDefaultAddress(id, user.getUserId()))))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }
}
