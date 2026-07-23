package com.nhcwash.backend.controllers;

import java.util.List;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.ManualPaymentRequest;
import com.nhcwash.backend.models.dtos.OrderDTO;
import com.nhcwash.backend.models.dtos.OrderRefundRequestDto;
import com.nhcwash.backend.models.dtos.OrderStatusUpdateDTO;
import com.nhcwash.backend.services.OrderService;
import com.nhcwash.backend.services.EmployeePermissionService;
import com.nhcwash.backend.services.PaymentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Staff-only listing of all client orders (back-office dashboards).
 * Secured via {@code /api/employee/**} in WebSecurityConfig.
 */
@RestController
@RequestMapping("/api/employee/orders")
@Tag(
        name = "Employé - Commandes",
        description = "Endpoints back-office (employé/admin) pour consulter et gérer les commandes."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class EmployeeOrderController {

    private static final Logger log = LoggerFactory.getLogger(EmployeeOrderController.class);

    private static final String DEFAULT_LANG = "fr";

    private final OrderService orderService;
    private final PaymentService paymentService;
    private final EmployeePermissionService employeePermissionService;
    private final DtoConverter dtoConverter;

    @GetMapping
    @Operation(
            summary = "Lister toutes les commandes (staff)",
            description = "Retourne la liste de toutes les commandes pour les besoins back-office (employé/admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (rôle insuffisant)")
    })
    public ResponseEntity<List<OrderDTO>> listAllOrders(
            @Parameter(description = "Code de langue pour les libellés.", example = "fr")
            @RequestParam(name = "lang", defaultValue = DEFAULT_LANG) String lang) {
        List<OrderDTO> body = orderService.findAllOrdersForStaff().stream()
                .map(o -> dtoConverter.toOrderDto(o, lang))
                .collect(Collectors.toList());
        return ResponseEntity.ok(body);
    }

    /**
     * Lookup by public reference (e.g. {@code CMD-018} from customer QR) or numeric id string.
     */
    @GetMapping("/by-reference/{ref}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_EMPLOYEE')")
    @Operation(
            summary = "Rechercher une commande par référence",
            description = "Retourne une commande à partir d'une référence (ex. issue d'un QR code)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Commande retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (rôle insuffisant)"),
            @ApiResponse(responseCode = "404", description = "Commande introuvable")
    })
    public ResponseEntity<OrderDTO> getOrderForStaffByReference(
            @Parameter(description = "Référence de commande (ex. CMD-018).", example = "CMD-018", required = true)
            @PathVariable(name = "ref") String ref,
            @Parameter(description = "Code de langue pour les libellés.", example = "fr")
            @RequestParam(name = "lang", defaultValue = DEFAULT_LANG) String lang
    ) {
        var order = orderService.getOrderForStaffByReference(ref);
        return ResponseEntity.ok(dtoConverter.toOrderDto(order, lang));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_EMPLOYEE')")
    @Operation(
            summary = "Lire une commande (staff)",
            description = "Retourne le détail d'une commande pour les rôles employé/admin."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Commande retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (rôle insuffisant)"),
            @ApiResponse(responseCode = "404", description = "Commande introuvable")
    })
    public ResponseEntity<OrderDTO> getOrderForStaff(
            @Parameter(description = "Identifiant de la commande.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @Parameter(description = "Code de langue pour les libellés.", example = "fr")
            @RequestParam(name = "lang", defaultValue = DEFAULT_LANG) String lang
    ) {
        var order = orderService.getOrderForStaff(id);
        return ResponseEntity.ok(dtoConverter.toOrderDto(order, lang));
    }

    /**
     * Counter payment (cash or physical terminal) — bypasses Stripe.
     */
    @PostMapping("/{id}/pay-manual")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_EMPLOYEE')")
    @Operation(
            summary = "Enregistrer un paiement sur place",
            description = "Enregistre un paiement manuel (cash/terminal) pour une commande, sans passer par Stripe."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paiement enregistré, commande retournée"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (rôle insuffisant)"),
            @ApiResponse(responseCode = "404", description = "Commande introuvable")
    })
    public ResponseEntity<OrderDTO> payManual(
            @Parameter(description = "Identifiant de la commande.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @Valid @RequestBody ManualPaymentRequest body) {
        employeePermissionService.assertCanRecordOnsitePayment(id);
        paymentService.recordOnsiteManualPayment(id, body.getMethod());
        var updated = orderService.getOrderForStaff(id);
        return ResponseEntity.ok(dtoConverter.toOrderDto(updated, DEFAULT_LANG));
    }

    /**
     * Advance or cancel order status (employee / admin). URL prefix is also restricted in
     * {@link com.nhcwash.backend.configs.WebSecurityConfig}.
     */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ADMIN', 'ROLE_EMPLOYEE', 'EMPLOYEE')")
    @Operation(
            summary = "Mettre à jour le statut d'une commande",
            description = "Met à jour le statut d'une commande (workflow back-office) pour les rôles employé/admin."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Statut mis à jour, commande retournée"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (rôle insuffisant)"),
            @ApiResponse(responseCode = "404", description = "Commande introuvable")
    })
    public ResponseEntity<OrderDTO> updateOrderStatus(
            @Parameter(description = "Identifiant de la commande.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @Valid @RequestBody OrderStatusUpdateDTO body) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        log.debug(
                "PATCH /api/employee/orders/{}/status status={} principal={} authorities={}",
                id,
                body.getStatus(),
                auth != null ? auth.getName() : "null",
                auth != null ? auth.getAuthorities() : "null");
        var updated = orderService.updateOrderStatus(id, body.getStatus());
        return ResponseEntity.ok(dtoConverter.toOrderDto(updated, DEFAULT_LANG));
    }

    /**
     * Full refund of the succeeded payment (Stripe API or manual note for on-site payments).
     */
    @PostMapping("/{id}/refund")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_EMPLOYEE')")
    @Operation(
            summary = "Rembourser une commande (staff)",
            description = "Effectue un remboursement de la commande (Stripe ou note manuelle selon le mode de paiement)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Commande remboursée, commande retournée"),
            @ApiResponse(responseCode = "400", description = "Requête invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (rôle insuffisant)"),
            @ApiResponse(responseCode = "404", description = "Commande introuvable")
    })
    public ResponseEntity<OrderDTO> refundOrder(
            @Parameter(description = "Identifiant de la commande.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @RequestBody(required = false) OrderRefundRequestDto body) {
        String note = body != null ? body.getManualNote() : null;
        var updated = orderService.refundOrder(id, note);
        return ResponseEntity.ok(dtoConverter.toOrderDto(updated, DEFAULT_LANG));
    }
}
