package com.nhcwash.backend.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.MarkAsPaidRequestDto;
import com.nhcwash.backend.models.dtos.OrderDTO;
import com.nhcwash.backend.models.dtos.OrderRefundRequestDto;
import com.nhcwash.backend.models.enumerations.PaymentMethod;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.services.EmployeePermissionService;
import com.nhcwash.backend.services.OrderService;
import com.nhcwash.backend.util.AuditLog;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Admin-style order actions also available to employees when explicitly allowed in
 * {@link com.nhcwash.backend.configs.WebSecurityConfig}.
 */
@RestController
@RequestMapping("/api/admin/orders")
@Tag(
        name = "Admin - Commandes",
        description = "Actions administratives sur les commandes (paiement manuel, remboursement)."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminOrderController {

    private static final String DEFAULT_LANG = "fr";

    private final OrderService orderService;
    private final EmployeePermissionService employeePermissionService;
    private final DtoConverter dtoConverter;

    /**
     * Records manual payment (cash or on-site terminal), sets order to {@code PAID}, creates invoice if needed.
     * Idempotent if a succeeded payment already exists.
     */
    @PostMapping("/{id}/mark-as-paid")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_EMPLOYEE')")
    @Operation(
            summary = "Marquer une commande comme payée (manuel)",
            description = "Enregistre un paiement manuel (cash/terminal), passe la commande en PAID et crée la facture si nécessaire."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Commande mise à jour"),
            @ApiResponse(responseCode = "400", description = "Requête invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin/employé requis)"),
            @ApiResponse(responseCode = "404", description = "Commande introuvable (à confirmer)")
    })
    public ResponseEntity<OrderDTO> markAsPaid(
            @Parameter(description = "Identifiant de la commande.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @RequestBody(required = false) MarkAsPaidRequestDto body,
            Authentication authentication) {
        employeePermissionService.assertCanRecordOnsitePayment(id);
        PaymentMethod method = body != null && body.getMethod() != null ? body.getMethod() : PaymentMethod.CASH;
        String actor = authentication != null ? authentication.getName() : null;
        Order order = orderService.markOrderAsPaidManually(id, method, actor);
        return ResponseEntity.ok(dtoConverter.toOrderDto(order, DEFAULT_LANG));
    }

    /**
     * Full refund — same behaviour as {@code POST /api/employee/orders/{id}/refund}; exposed under {@code /api/admin}
     * so back-office UIs can use one prefix (see WebSecurityConfig for EMPLOYEE access).
     */
    @PostMapping("/{id}/refund")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_EMPLOYEE', 'ADMIN', 'EMPLOYEE', 'Admin', 'Employee')")
    @Operation(
            summary = "Rembourser une commande",
            description = "Effectue un remboursement complet de la commande (Stripe ou note manuelle selon le mode de paiement)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Commande remboursée"),
            @ApiResponse(responseCode = "400", description = "Requête invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin/employé requis)"),
            @ApiResponse(responseCode = "404", description = "Commande introuvable (à confirmer)")
    })
    public ResponseEntity<OrderDTO> refundOrder(
            @Parameter(description = "Identifiant de la commande.", example = "1", required = true)
            @PathVariable(name = "id") Long id,
            @RequestBody(required = false) OrderRefundRequestDto body) {
        String actor = SecurityContextHolder.getContext().getAuthentication().getName();
        AuditLog.info("AUDIT refund orderId={} by={}", id, actor);
        String note = body != null ? body.getManualNote() : null;
        var updated = orderService.refundOrder(id, note);
        return ResponseEntity.ok(dtoConverter.toOrderDto(updated, DEFAULT_LANG));
    }
}
