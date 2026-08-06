package com.nhcwash.backend.services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.entities.Invoice;
import com.nhcwash.backend.models.entities.InvoiceLine;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.OrderItem;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.repositories.InvoiceRepository;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.util.LanguagePreference;
import com.nhcwash.backend.util.TranslationResolver;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class InvoiceService {

    /**
     * Taux de TVA appliqué aux nouvelles factures, en pourcentage. Surchargeable par la variable
     * d'environnement {@code NHCWASH_VAT_RATE} (voir {@code application.properties}) : un changement de taux
     * ne demande plus de recompilation. La valeur par défaut, 21, est le taux belge standard — comportement
     * inchangé tant que la propriété n'est pas définie.
     *
     * <p>Rétro-compatible : le taux est figé sur chaque facture ({@code Invoice#vatRate}) et c'est cette
     * valeur persistée que relit le PDF. Les factures déjà émises conservent donc leur taux d'origine.
     */
    @Value("${nhcwash.invoice.vat-rate-percent:21}")
    private BigDecimal vatRatePercent;

    private final InvoiceRepository invoiceRepository;
    private final OrderRepository orderRepository;

    /**
     * Idempotent: returns the existing invoice or creates one (same rules as Stripe / manual payment flows).
     */
    @Transactional
    public Invoice findOrCreateInvoiceForOrder(Order order) {
        return invoiceRepository.findByOrder_OrderId(order.getOrderId())
                .orElseGet(() -> {
                    try {
                        return createInvoiceForOrder(order);
                    } catch (ResponseStatusException e) {
                        if (e.getStatusCode() == HttpStatus.CONFLICT) {
                            return invoiceRepository.findByOrder_OrderId(order.getOrderId())
                                    .orElseThrow(() -> e);
                        }
                        throw e;
                    }
                });
    }

    @Transactional
    public Invoice createInvoiceForOrder(Order order) {
        if (invoiceRepository.findByOrder_OrderId(order.getOrderId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Une facture existe déjà pour cette commande");
        }

        // Language is snapshotted at creation and never changes on re-download.
        String invoiceLang = resolveInvoiceLanguage(order);

        // Catalogue prices are VAT-inclusive (TTC): the sum of the order lines IS the amount actually charged.
        BigDecimal totalTtc = BigDecimal.ZERO;
        List<InvoiceLine> lines = new ArrayList<>();

        for (OrderItem item : order.getItems()) {
            InvoiceLine line = new InvoiceLine();
            com.nhcwash.backend.models.entities.Service svc = item.getService();
            // Snapshot the line label resolved into the invoice language (falls back to French base / articleType).
            String label;
            if (svc != null) {
                label = TranslationResolver.resolve(svc.getName(), svc.getNameTranslations(), invoiceLang);
            } else {
                label = item.getArticleType() != null ? item.getArticleType() : "Article";
            }
            line.setLabel(label);
            line.setPricingUnit(svc != null && svc.getPricingUnit() != null ? svc.getPricingUnit().name() : null);
            line.setSystemCode(svc != null ? svc.getSystemCode() : null);
            line.setQuantity(item.getQuantity());

            BigDecimal unit = item.getUnitPriceEstimated() != null ? item.getUnitPriceEstimated() : BigDecimal.ZERO;
            BigDecimal lineTotal = item.getLineTotalEstimated() != null
                    ? item.getLineTotalEstimated()
                    : unit.multiply(BigDecimal.valueOf(item.getQuantity()));
            line.setUnitPrice(unit);
            line.setLineTotal(lineTotal);
            totalTtc = totalTtc.add(lineTotal);
            lines.add(line);
        }

        // Break the VAT-inclusive total out into HT + VAT. The charged total is never altered:
        //   subtotal HT = total / (1 + rate/100), VAT = total - subtotal HT.
        BigDecimal vatRate = vatRatePercent;
        BigDecimal total = totalTtc;
        BigDecimal divisor = BigDecimal.ONE.add(vatRate.divide(BigDecimal.valueOf(100)));
        BigDecimal subtotal = total.divide(divisor, 2, RoundingMode.HALF_UP);
        BigDecimal vatAmount = total.subtract(subtotal);

        Invoice invoice = new Invoice();
        invoice.setOrder(order);
        invoice.setInvoiceNumber("INV-" + order.getOrderId());
        invoice.setIssuedAt(LocalDateTime.now());
        invoice.setLanguage(invoiceLang);
        invoice.setVatRate(vatRate);
        invoice.setSubtotal(subtotal);
        invoice.setVatAmount(vatAmount);
        invoice.setTotal(total);

        for (InvoiceLine line : lines) {
            line.setInvoice(invoice);
        }
        invoice.setLines(lines);

        return invoiceRepository.save(invoice);
    }

    private static final Set<String> SUPPORTED_INVOICE_LANGS = Set.of("fr", "en", "nl", "de");

    /**
     * Invoice language snapshot: order checkout language → client preference → langue par défaut du site.
     *
     * <p>Le dernier repli suivait le français en dur. Une facture émise pour un client sans préférence
     * partait donc en français même sur un site configuré en anglais — incohérent avec la langue dans
     * laquelle ce client venait de commander.
     */
    private static String resolveInvoiceLanguage(Order order) {
        String lang = order.getCheckoutLanguage();
        if (lang == null || lang.isBlank()) {
            User client = order.getClient();
            lang = client != null ? client.getPreferredLanguage() : null;
        }
        String siteDefault = LanguagePreference.templateSuffix(LanguagePreference.siteDefault());
        if (lang == null || lang.isBlank()) {
            return siteDefault;
        }
        String normalized = TranslationResolver.normalizeLang(lang);
        return SUPPORTED_INVOICE_LANGS.contains(normalized) ? normalized : siteDefault;
    }

    @Transactional(readOnly = true)
    public Invoice getInvoiceByIdForUser(Long invoiceId, Long userId) {
        Invoice invoice = invoiceRepository.findWithDetailsById(invoiceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Facture introuvable"));
        if (!invoice.getOrder().getClient().getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé à cette facture");
        }
        return invoice;
    }

    /**
     * Full {@link Order} graph for PDF generation (same as {@code GET /api/orders/{id}/invoice}), keyed by invoice id.
     */
    @Transactional(readOnly = true)
    public Order getOrderForInvoicePdfByInvoiceId(Long invoiceId, Long userId) {
        Invoice invoice = getInvoiceByIdForUser(invoiceId, userId);
        Long orderId = invoice.getOrder().getOrderId();
        return orderRepository.findWithDetailsByIdAndClient_UserId(orderId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable"));
    }
}
