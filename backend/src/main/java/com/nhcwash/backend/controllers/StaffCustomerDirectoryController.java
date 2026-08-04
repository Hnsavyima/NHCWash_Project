package com.nhcwash.backend.controllers;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.StaffCustomerDTO;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.UserAddressService;
import com.nhcwash.backend.util.AuditLog;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Annuaire client en lecture seule pour le personnel.
 *
 * <p>Raison d'être : quand un problème survient sur une commande et qu'aucun administrateur n'est
 * joignable, l'employé doit pouvoir contacter le client. L'écran d'administration des comptes n'est
 * PAS ouvert au personnel — il porte des actions destructrices (désactivation, réinitialisation de
 * mot de passe, archivage). D'où un point d'entrée séparé, sans aucune écriture.
 *
 * <p><b>Restriction de périmètre, appliquée côté serveur.</b> Seuls les comptes CLIENT sont
 * retournés, par le filtre {@code role.name = ROLE_CLIENT} de la requête elle-même. Un employé ne
 * peut donc pas lister ses collègues ni les administrateurs, même en appelant l'API directement :
 * la restriction ne dépend d'aucun filtrage d'affichage.
 */
@RestController
@RequestMapping("/api/employee/customers")
@Tag(
        name = "Personnel - Annuaire client",
        description = "Consultation en lecture seule des coordonnées client (employé/admin)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class StaffCustomerDirectoryController {

    private final UserRepository userRepository;
    private final UserAddressService userAddressService;
    private final DtoConverter dtoConverter;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ADMIN','ROLE_EMPLOYEE','EMPLOYEE')")
    @Operation(
            summary = "Lister les clients (annuaire, lecture seule)",
            description = "Retourne nom, email, téléphone et adresse par défaut des comptes CLIENT "
                    + "uniquement. Aucune donnée d'administration (rôle, état, archivage) n'est exposée."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (personnel requis)")
    })
    public ResponseEntity<List<StaffCustomerDTO>> listCustomers() {
        // Comptes CLIENT uniquement, et jamais les comptes archivés (RGPD : un compte supprimé ne doit
        // plus apparaître dans un annuaire de contact).
        List<User> clients = userRepository.findByRole_NameIn(List.of(RoleNames.CLIENT)).stream()
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()) && u.getDeletedAt() == null)
                .sorted((a, b) -> b.getUserId().compareTo(a.getUserId()))
                .collect(Collectors.toList());

        // Une seule requête d'adresses pour tout le lot (réutilise le lot de la phase 7) : pas de N+1.
        Map<Long, String> addresses = userAddressService.defaultAddressSummariesFor(
                clients.stream().map(User::getUserId).collect(Collectors.toList()));

        List<StaffCustomerDTO> body = clients.stream()
                .map(u -> dtoConverter.toStaffCustomerDto(u, addresses.get(u.getUserId())))
                .collect(Collectors.toList());

        // Des données personnelles sont lues par du personnel : la consultation laisse une trace,
        // au même titre que AUDIT admin-user-list.
        AuditLog.info("AUDIT staff-customer-directory by={} role={} count={}",
                currentUserEmail(), currentUserRole(), body.size());
        return ResponseEntity.ok(body);
    }

    private static String currentUserEmail() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : auth.getName();
    }

    private static String currentUserRole() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities() == null) return null;
        return auth.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .collect(Collectors.joining(","));
    }
}
