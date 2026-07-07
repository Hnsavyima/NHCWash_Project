package com.nhcwash.backend.controllers;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.CheckoutSessionUrlDto;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.PaymentResultDTO;
import com.nhcwash.backend.models.dtos.StripePaymentConfirmDto;
import com.nhcwash.backend.models.enumerations.CheckoutPaymentMode;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.PaymentStatus;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.PaymentRepository;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.PaymentService;
import com.nhcwash.backend.services.StripeService;
import com.stripe.model.Event;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/api/payments")
@Tag(
        name = "Paiements",
        description = "Paiement d'une commande via Stripe Checkout et confirmation côté backend."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
@Slf4j
public class PaymentController {

    private final PaymentService paymentService;
    private final StripeService stripeService;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final DtoConverter dtoConverter;

    @Value("${app.frontend.url:http://localhost:5173}")
    private String appFrontendUrl;

    /**
     * Starts Stripe Checkout for the caller's order; client redirects to the returned URL.
     */
    @PostMapping("/order/{orderId}")
    @Operation(
            summary = "Créer une session Stripe Checkout",
            description = """
                    Crée une session Stripe Checkout pour une commande appartenant au client authentifié.

                    Le frontend redirige ensuite l'utilisateur vers l'URL Stripe retournée.
                    Endpoint protégé (JWT requis).
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "URL de session Checkout retournée"),
            @ApiResponse(responseCode = "400", description = "Commande invalide (annulée, déjà payée, mode paiement incompatible, etc.)"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (commande n'appartient pas au client)"),
            @ApiResponse(responseCode = "404", description = "Commande ou utilisateur introuvable")
    })
    public ResponseEntity<CheckoutSessionUrlDto> createCheckoutSession(
            @Parameter(description = "Identifiant de la commande à payer.", example = "1", required = true)
            @PathVariable(name = "orderId") Long orderId
    ) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> {
                    var order = orderRepository.findWithDetailsById(orderId)
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable"));
                    if (!order.getClient().getUserId().equals(user.getUserId())) {
                        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé à cette commande");
                    }
                    if (order.getStatus() == OrderStatus.CANCELLED) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Commande annulée");
                    }
                    if (order.getCheckoutPaymentMode() == CheckoutPaymentMode.CASH_ON_SITE) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "Cette commande est en paiement sur place : aucune session Stripe n'est nécessaire.");
                    }
                    if (order.getStatus() == OrderStatus.PAID
                            || paymentRepository.existsByOrder_OrderIdAndStatus(orderId, PaymentStatus.SUCCEEDED)) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Commande déjà payée");
                    }
                    String url = stripeService.createCheckoutSession(order, appFrontendUrl);
                    return ResponseEntity.ok(new CheckoutSessionUrlDto(url));
                })
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
    }

    /**
     * Confirms Stripe Checkout after redirect: verifies session is paid, then records payment + invoice.
     */
    @PostMapping("/confirm")
    @Operation(
            summary = "Confirmer un paiement Stripe",
            description = """
                    Confirme le paiement après redirection Stripe : vérifie la session, puis enregistre le paiement
                    et génère la facture associée si nécessaire.

                    Endpoint protégé (JWT requis).
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paiement confirmé et résultat retourné"),
            @ApiResponse(responseCode = "400", description = "Données invalides ou session Stripe incohérente"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<PaymentResultDTO> confirmStripe(@Valid @RequestBody StripePaymentConfirmDto dto) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> {
                    var result = paymentService.confirmStripeCheckout(dto.getOrderId(), user.getUserId(),
                            dto.getSessionId());
                    PaymentResultDTO body = new PaymentResultDTO(
                            dtoConverter.toPaymentDto(result.payment()),
                            dtoConverter.toInvoiceDto(result.invoice()));
                    return ResponseEntity.ok(body);
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    /**
     * Stripe webhook: authenticated by the Stripe signature (not by JWT), so it fulfills orders even when the
     * customer never returns to the success URL — providing asynchronous reconciliation. Idempotent.
     */
    @PostMapping("/webhook")
    @SecurityRequirements
    @Operation(
            summary = "Webhook Stripe",
            description = """
                    Endpoint appelé par Stripe (non authentifié par JWT — la signature Stripe fait foi).
                    Vérifie la signature puis, sur `checkout.session.completed` /
                    `checkout.session.async_payment_succeeded`, enregistre le paiement, marque la commande
                    payée et génère la facture (idempotent). Assure la réconciliation asynchrone.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Événement reçu (traité ou ignoré volontairement)"),
            @ApiResponse(responseCode = "400", description = "Signature Stripe manquante ou invalide"),
            @ApiResponse(responseCode = "503", description = "Webhook non configuré (secret manquant)")
    })
    public ResponseEntity<String> handleStripeWebhook(
            @RequestBody String payload,
            @RequestHeader(value = "Stripe-Signature", required = false) String signatureHeader
    ) {
        if (signatureHeader == null || signatureHeader.isBlank()) {
            return ResponseEntity.badRequest().body("Signature manquante");
        }

        // Throws 400 (invalid signature) / 503 (not configured) — surfaced to Stripe as a non-2xx (it will retry).
        Event event = stripeService.constructWebhookEvent(payload, signatureHeader);

        String type = event.getType();
        if ("checkout.session.completed".equals(type)
                || "checkout.session.async_payment_succeeded".equals(type)) {
            StripeObject object = event.getDataObjectDeserializer().getObject().orElse(null);
            if (object instanceof Session session) {
                Long orderId = parseOrderId(session);
                if (orderId != null) {
                    try {
                        paymentService.confirmStripeCheckoutFromWebhook(orderId, session.getId());
                    } catch (ResponseStatusException e) {
                        // Business reject (already paid, cancelled, amount mismatch…): acknowledge to avoid retry storms.
                        log.warn("Webhook Stripe ignoré pour la commande {} : {}", orderId, e.getReason());
                    }
                }
            }
        }

        return ResponseEntity.ok("received");
    }

    /** Order id from Checkout Session — {@code client_reference_id} first, then {@code metadata.order_id}. */
    private static Long parseOrderId(Session session) {
        String ref = session.getClientReferenceId();
        if ((ref == null || ref.isBlank()) && session.getMetadata() != null) {
            ref = session.getMetadata().get("order_id");
        }
        if (ref == null || ref.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(ref.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
