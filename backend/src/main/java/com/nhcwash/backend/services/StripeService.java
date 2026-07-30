package com.nhcwash.backend.services;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.OrderItem;
import com.stripe.Stripe;
import com.stripe.exception.ApiConnectionException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import com.stripe.param.checkout.SessionRetrieveParams;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class StripeService {

    @Value("${stripe.api.key:}")
    private String stripeApiKey;

    @Value("${stripe.webhook.secret:}")
    private String stripeWebhookSecret;

    /** Délai d'établissement de connexion vers l'API Stripe, en millisecondes. */
    private static final int CONNECT_TIMEOUT_MS = 10_000;

    /** Délai de lecture d'une réponse Stripe, en millisecondes. */
    private static final int READ_TIMEOUT_MS = 30_000;

    @PostConstruct
    public void initStripeApiKey() {
        // Délais explicites : sans eux, le SDK applique ses valeurs par défaut (30 s / 80 s) et une panne
        // Stripe immobilise un thread de requête jusqu'à 80 secondes. Les statiques globales couvrent tous
        // les appels du service (Session.create, Session.retrieve, Refund.create) en un seul endroit.
        Stripe.setConnectTimeout(CONNECT_TIMEOUT_MS);
        Stripe.setReadTimeout(READ_TIMEOUT_MS);
        if (stripeApiKey == null || stripeApiKey.isBlank()) {
            log.warn("stripe.api.key is empty — Stripe Checkout will fail until configured");
            return;
        }
        Stripe.apiKey = stripeApiKey.trim();
    }

    /** True when a webhook signing secret is configured, so incoming Stripe webhooks can be verified. */
    public boolean isWebhookConfigured() {
        return stripeWebhookSecret != null && !stripeWebhookSecret.isBlank();
    }

    /**
     * Verifies the {@code Stripe-Signature} header against the raw payload and returns the parsed event.
     * Throws {@code 503} if no webhook secret is configured, {@code 400} if the signature is invalid.
     */
    public Event constructWebhookEvent(String payload, String signatureHeader) {
        if (!isWebhookConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Webhook Stripe non configuré (stripe.webhook.secret manquant)");
        }
        try {
            return Webhook.constructEvent(payload, signatureHeader, stripeWebhookSecret.trim());
        } catch (SignatureVerificationException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Signature Stripe invalide");
        }
    }

    /**
     * Creates a Stripe Checkout Session for the given order (EUR, line items from {@link Order#getItems()}).
     */
    public String createCheckoutSession(Order order, String frontendUrl) {
        if (stripeApiKey == null || stripeApiKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Paiement en ligne indisponible : clé Stripe non configurée");
        }
        if (order.getItems() == null || order.getItems().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Commande sans lignes");
        }

        String base = frontendUrl == null ? "" : frontendUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "URL frontend invalide");
        }

        Long orderId = order.getOrderId();
        String successUrl = base + "/dashboard/orders/" + orderId
                + "?payment=success&session_id={CHECKOUT_SESSION_ID}";
        String cancelUrl = base + "/dashboard/orders/" + orderId + "?payment=cancel";

        SessionCreateParams.Builder paramsBuilder = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setClientReferenceId(String.valueOf(orderId))
                .putMetadata("order_id", String.valueOf(orderId))
                .setSuccessUrl(successUrl)
                .setCancelUrl(cancelUrl);

        int lineItemsAdded = 0;
        for (OrderItem item : order.getItems()) {
            BigDecimal unit = item.getUnitPriceEstimated() != null ? item.getUnitPriceEstimated() : BigDecimal.ZERO;
            long unitAmountCents = eurosToStripeCents(unit);
            if (unitAmountCents <= 0) {
                continue;
            }
            int rawQty = item.getQuantity() != null ? item.getQuantity() : 0;
            long quantity = Math.max(1L, rawQty);
            String name = item.getArticleType();
            if (name == null || name.isBlank()) {
                name = item.getService() != null && item.getService().getName() != null
                        ? item.getService().getName()
                        : "Service";
            }
            paramsBuilder.addLineItem(
                    SessionCreateParams.LineItem.builder()
                            .setQuantity(quantity)
                            .setPriceData(
                                    SessionCreateParams.LineItem.PriceData.builder()
                                            .setCurrency("eur")
                                            .setUnitAmount(unitAmountCents)
                                            .setProductData(
                                                    SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                                            .setName(name)
                                                            .build())
                                            .build())
                            .build());
            lineItemsAdded++;
        }

        if (lineItemsAdded == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Montant de commande invalide pour Stripe (montants unitaires requis)");
        }

        SessionCreateParams params = paramsBuilder.build();

        try {
            Session session = Session.create(params);
            if (session.getUrl() == null || session.getUrl().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Stripe n'a pas retourné d'URL de session");
            }
            return session.getUrl();
        } catch (ApiConnectionException e) {
            // Panne réseau ou dépassement de délai côté Stripe : ce n'est PAS une erreur de saisie du
            // client. Renvoyer 400 laissait entendre « vos données sont invalides » alors que la commande
            // est correcte et que seule la passerelle est injoignable. 503 dit la vérité et autorise le
            // client à réessayer (cf. le chemin de remboursement, qui utilisait déjà un 5xx).
            log.error("Stripe connectivity error: {}", e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Passerelle de paiement momentanément injoignable. Merci de réessayer.");
        } catch (StripeException e) {
            log.error("Stripe error: {}", e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment gateway error");
        }
    }

    /**
     * Stripe {@code unit_amount} is in the smallest currency unit (cents for EUR), as a non-negative integer.
     * Uses {@link BigDecimal} end-to-end to avoid floating-point drift.
     */
    private static long eurosToStripeCents(BigDecimal unitPriceEur) {
        if (unitPriceEur == null || unitPriceEur.signum() <= 0) {
            return 0L;
        }
        return unitPriceEur
                .multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    /**
     * Creates a full refund for a Checkout Session ({@code cs_…}) or PaymentIntent ({@code pi_…}) id stored as
     * {@code providerTxId}. Returns the Stripe refund id ({@code re_…}).
     */
    public String refundStripePayment(String providerTxId) {
        if (stripeApiKey == null || stripeApiKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Remboursement Stripe indisponible : clé Stripe non configurée");
        }
        String id = providerTxId == null ? "" : providerTxId.trim();
        if (id.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Identifiant de transaction Stripe manquant");
        }
        try {
            if (id.startsWith("cs_")) {
                SessionRetrieveParams sp = SessionRetrieveParams.builder().addExpand("payment_intent").build();
                Session session = Session.retrieve(id, sp, null);
                String paymentIntentId = resolvePaymentIntentId(session);
                if (paymentIntentId == null || paymentIntentId.isBlank()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Session Stripe sans payment intent — remboursement impossible");
                }
                Refund refund = Refund.create(
                        RefundCreateParams.builder().setPaymentIntent(paymentIntentId).build());
                return refund.getId();
            }
            if (id.startsWith("pi_")) {
                Refund refund = Refund.create(RefundCreateParams.builder().setPaymentIntent(id).build());
                return refund.getId();
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Identifiant Stripe non supporté pour un remboursement (attendu cs_… ou pi_…)");
        } catch (ApiConnectionException e) {
            // Même distinction que pour le checkout : injoignable ≠ requête invalide.
            log.error("Stripe refund connectivity error: {}", e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Passerelle de paiement momentanément injoignable. Merci de réessayer.");
        } catch (StripeException e) {
            log.error("Stripe refund error: {}", e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Stripe : " + e.getMessage());
        }
    }

    private static String resolvePaymentIntentId(Session session) {
        if (session == null) {
            return null;
        }
        Object expanded = session.getPaymentIntentObject();
        if (expanded instanceof PaymentIntent pi) {
            return pi.getId();
        }
        return session.getPaymentIntent();
    }
}
