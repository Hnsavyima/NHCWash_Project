package com.nhcwash.backend.controllers;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.OrderDTO;
import com.nhcwash.backend.models.dtos.OrderRequestDTO;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.InvoicePdfService;
import com.nhcwash.backend.services.OrderService;

import java.util.List;
import java.util.stream.Collectors;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/orders")
@Tag(
        name = "Commandes client",
        description = "Gestion des commandes côté client (liste, détail, création) et téléchargement de facture PDF."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class OrderController {

    private static final String DEFAULT_LANG = "fr";

    private final OrderService orderService;
    private final UserRepository userRepository;
    private final DtoConverter dtoConverter;
    private final InvoicePdfService invoicePdfService;

    @GetMapping
    @Operation(
            summary = "Lister mes commandes",
            description = "Retourne la liste des commandes du client associé au JWT."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée avec succès"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<List<OrderDTO>> listMyOrders(
            @Parameter(description = "Code de langue pour les libellés.", example = "fr")
            @RequestParam(name = "lang", defaultValue = DEFAULT_LANG) String lang) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> {
                    List<OrderDTO> body = orderService.findOrdersForClient(user.getUserId()).stream()
                            .map(o -> dtoConverter.toOrderDto(o, lang))
                            .collect(Collectors.toList());
                    return ResponseEntity.ok(body);
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Lire une commande",
            description = "Retourne le détail d'une commande appartenant au client authentifié."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Commande retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Commande ou utilisateur introuvable")
    })
    public ResponseEntity<OrderDTO> getOrder(
            @Parameter(description = "Identifiant de la commande.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @Parameter(description = "Code de langue pour les libellés.", example = "fr")
            @RequestParam(name = "lang", defaultValue = DEFAULT_LANG) String lang
    ) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> {
                    var order = orderService.getOrderForClient(id, user.getUserId());
                    return ResponseEntity.ok(dtoConverter.toOrderDto(order, lang));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    /**
     * PDF invoice. Clients may only download their own order ({@link OrderService#getOrderForClient});
     * staff may download any order ({@link OrderService#getOrderForStaff}). No {@code @PreAuthorize} — URL
     * rules are in {@link com.nhcwash.backend.configs.WebSecurityConfig}.
     */
    @GetMapping("/{id}/invoice")
    @Operation(
            summary = "Télécharger la facture PDF d'une commande",
            description = """
                    Retourne le fichier PDF de la facture associée à la commande.

                    Accès :
                    - client : uniquement ses propres commandes ;
                    - staff (employé/admin) : accès étendu (règles définies dans la configuration de sécurité).
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "PDF retourné"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Commande ou utilisateur introuvable")
    })
    public ResponseEntity<byte[]> downloadInvoicePdf(
            @Parameter(description = "Identifiant de la commande.", example = "1", required = true)
            @PathVariable(name = "id") Long id
    ) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> {
                    var order = isStaffOrderInvoiceAccess(authentication)
                            ? orderService.getOrderForStaff(id)
                            : orderService.getOrderForClient(id, user.getUserId());
                    byte[] pdf = invoicePdfService.generatePaidOrderInvoicePdf(order);
                    String filename = "facture_CMD-" + String.format("%03d", id) + ".pdf";
                    return ResponseEntity.ok()
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE)
                            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                            .body(pdf);
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    /** Admin / employee: full order access for support and back-office (not limited to own client id). */
    private static boolean isStaffOrderInvoiceAccess(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> RoleNames.ADMIN.equals(a) || RoleNames.EMPLOYEE.equals(a)
                        || "ADMIN".equals(a) || "EMPLOYEE".equals(a)
                        || "ROLE_Admin".equals(a) || "Admin".equals(a) || "Employee".equals(a));
    }

    @PostMapping
    @Operation(
            summary = "Créer une commande",
            description = """
                    Permet au client authentifié de créer une commande à partir d'une liste d'articles/services.
                    Le contenu exact dépend du DTO de requête (articles, quantités, options, etc.).
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Commande créée/retournée"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<OrderDTO> placeOrder(@Valid @RequestBody OrderRequestDTO dto) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> {
                    var order = orderService.createOrder(dto, user.getUserId());
                    return ResponseEntity.ok(dtoConverter.toOrderDto(order, DEFAULT_LANG));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }
}
