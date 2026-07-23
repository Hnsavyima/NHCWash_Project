package com.nhcwash.backend.services;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.xhtmlrenderer.pdf.ITextRenderer;

import com.nhcwash.backend.models.entities.GlobalSettings;
import com.nhcwash.backend.models.entities.Invoice;
import com.nhcwash.backend.models.entities.InvoiceLine;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.Payment;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.PaymentMethod;
import com.nhcwash.backend.models.enumerations.PaymentStatus;
import com.nhcwash.backend.repositories.InvoiceRepository;
import com.nhcwash.backend.repositories.OrderRepository;

@Service
public class InvoicePdfService {

    private static final DateTimeFormatter ISSUED_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    // Language-independent fallbacks used only when GlobalSettings has no value.
    private static final String COMPANY_ADDRESS_HTML_FALLBACK = "Avenue Dailly 111, 1030 Schaerbeek<br/>Belgique";
    private static final String COMPANY_VAT_FALLBACK = "BE 0000.000.000";

    private final InvoiceRepository invoiceRepository;
    private final OrderRepository orderRepository;
    private final InvoiceService invoiceService;
    private final SpringTemplateEngine pdfTemplateEngine;
    private final GlobalSettingsService globalSettingsService;

    public InvoicePdfService(InvoiceRepository invoiceRepository,
            OrderRepository orderRepository,
            InvoiceService invoiceService,
            @Qualifier("pdfTemplateEngine") SpringTemplateEngine pdfTemplateEngine,
            GlobalSettingsService globalSettingsService) {
        this.invoiceRepository = invoiceRepository;
        this.orderRepository = orderRepository;
        this.invoiceService = invoiceService;
        this.pdfTemplateEngine = pdfTemplateEngine;
        this.globalSettingsService = globalSettingsService;
    }

    /**
     * Client PDF invoices: one Thymeleaf template. Creates a missing {@link Invoice} for legacy or manual flows.
     * Refunded and cancelled (but invoiced) orders keep access — legal retention of the original invoice.
     */
    @Transactional
    public byte[] generatePaidOrderInvoicePdf(Order order) {
        if (order == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Commande invalide");
        }
        Order full = orderRepository.findWithDetailsById(order.getOrderId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable"));
        if (!allowsInvoiceDocument(full)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Aucune facture disponible pour cette commande");
        }
        Invoice invoice = invoiceRepository.findByOrder_OrderId(full.getOrderId())
                .orElseGet(() -> invoiceService.findOrCreateInvoiceForOrder(full));
        return buildInvoicePdf(full, invoice);
    }

    /**
     * True when an invoice exists, was refunded, is paid/delivered, or has a succeeded/refunded payment row.
     */
    private boolean allowsInvoiceDocument(Order o) {
        if (invoiceRepository.findByOrder_OrderId(o.getOrderId()).isPresent()) {
            return true;
        }
        if (o.getRefundDate() != null) {
            return true;
        }
        if (o.getStatus() == OrderStatus.PAID || o.getStatus() == OrderStatus.DELIVERED) {
            return true;
        }
        if (o.getPayments() != null) {
            return o.getPayments().stream()
                    .anyMatch(p -> p.getStatus() == PaymentStatus.SUCCEEDED
                            || p.getStatus() == PaymentStatus.REFUNDED);
        }
        return false;
    }

    /** Prefer succeeded payment for display; else latest refunded payment (original invoice still valid). */
    private static Payment findDisplayPayment(Order order) {
        if (order.getPayments() == null || order.getPayments().isEmpty()) {
            return null;
        }
        return order.getPayments().stream()
                .filter(p -> p.getStatus() == PaymentStatus.SUCCEEDED)
                .max(Comparator.comparing(Payment::getPaymentId, Comparator.nullsFirst(Long::compareTo)))
                .orElseGet(() -> order.getPayments().stream()
                        .filter(p -> p.getStatus() == PaymentStatus.REFUNDED)
                        .max(Comparator.comparing(Payment::getPaymentId, Comparator.nullsFirst(Long::compareTo)))
                        .orElse(null));
    }

    private byte[] buildInvoicePdf(Order order, Invoice invoice) {
        if (order == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Commande invalide");
        }
        if (invoice == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Facture introuvable");
        }

        User client = order.getClient();
        String customerName = "";
        String customerEmail = "";
        if (client != null) {
            String fn = client.getFirstName() != null ? client.getFirstName() : "";
            String ln = client.getLastName() != null ? client.getLastName() : "";
            customerName = (fn + " " + ln).trim();
            customerEmail = client.getEmail() != null ? client.getEmail() : "";
        }

        // Invoice language is snapshotted at creation; legacy rows (null) render in French.
        String lang = invoice.getLanguage() != null && !invoice.getLanguage().isBlank()
                ? invoice.getLanguage()
                : "fr";
        InvoicePdfLabels L = InvoicePdfLabels.of(lang);

        List<InvoicePdfLine> lines = new ArrayList<>();
        if (invoice.getLines() != null) {
            for (InvoiceLine line : invoice.getLines()) {
                // Fee/system styling keys on the system-service snapshot, not FLAT — so a purchased FLAT
                // service (e.g. Express) renders as a normal line, only true system lines (DELIVERY_FEE) are styled.
                boolean isFee = line.getSystemCode() != null;
                lines.add(new InvoicePdfLine(
                        line.getLabel() != null ? line.getLabel() : "—",
                        L.unitLabel(line.getPricingUnit()),
                        line.getQuantity() != null ? line.getQuantity() : 0,
                        line.getUnitPrice() != null ? line.getUnitPrice() : BigDecimal.ZERO,
                        line.getLineTotal() != null ? line.getLineTotal() : BigDecimal.ZERO,
                        isFee));
            }
        }

        BigDecimal subtotal = invoice.getSubtotal() != null ? invoice.getSubtotal() : BigDecimal.ZERO;
        BigDecimal vatRate = invoice.getVatRate() != null ? invoice.getVatRate() : BigDecimal.ZERO;
        BigDecimal vatAmount = invoice.getVatAmount() != null ? invoice.getVatAmount() : BigDecimal.ZERO;
        BigDecimal total = invoice.getTotal() != null ? invoice.getTotal() : BigDecimal.ZERO;

        String vatLineLabel = L.get("vatWord") + " (" + formatRatePlain(vatRate) + " %)";

        GlobalSettings site = safeSettings();

        // Context locale drives Thymeleaf number formatting (decimal comma for fr/nl/de, dot for en).
        Context ctx = new Context(L.locale());
        ctx.setVariable("companyName", site.getCompanyName());
        ctx.setVariable("tagline", L.get("tagline"));
        ctx.setVariable("companyAddressHtml", addressToHtml(site.getAddress()));
        ctx.setVariable("companyVat", formatVatLine(site.getVatNumber(), L));
        ctx.setVariable("documentTitle", L.get("documentTitle"));
        ctx.setVariable("invoiceNumber", invoice.getInvoiceNumber() != null ? invoice.getInvoiceNumber() : "—");
        ctx.setVariable("orderRef", String.format("CMD-%03d", order.getOrderId()));
        ctx.setVariable("issuedAt",
                invoice.getIssuedAt() != null ? invoice.getIssuedAt().format(ISSUED_FORMAT) : "—");
        ctx.setVariable("orderDateStr",
                order.getCreatedAt() != null ? L.longDateFormatter().format(order.getCreatedAt()) : "—");
        ctx.setVariable("customerName", customerName.isEmpty() ? "—" : customerName);
        ctx.setVariable("customerEmail", customerEmail.isEmpty() ? "—" : customerEmail);
        ctx.setVariable("billToLabel", L.get("billTo"));
        ctx.setVariable("metaOrderRefLabel", L.get("metaOrder"));
        ctx.setVariable("metaDateLabel", L.get("metaDate"));
        ctx.setVariable("metaStatusLabel", L.get("metaStatus"));
        ctx.setVariable("metaPaymentLabel", L.get("metaPayment"));
        ctx.setVariable("metaPaymentMeansLabel", L.get("metaPaymentMeans"));
        ctx.setVariable("metaPaymentRefLabel", L.get("metaPaymentRef"));
        ctx.setVariable("metaIssuedLabel", L.get("metaIssued"));
        ctx.setVariable("orderStatusLabel", formatOrderStatus(order.getStatus(), L));
        Payment displayPayment = findDisplayPayment(order);
        ctx.setVariable("paymentStatusLabel", formatPaymentStatus(order, displayPayment, L));
        fillOptionalPaymentLines(ctx, order, displayPayment, L);
        ctx.setVariable("linesSectionLabel", L.get("linesSection"));
        ctx.setVariable("colService", L.get("colService"));
        ctx.setVariable("colUnitLabel", L.get("colUnitLabel"));
        ctx.setVariable("colQty", L.get("colQty"));
        ctx.setVariable("colUnit", L.get("colUnitPrice"));
        ctx.setVariable("colLineTotal", L.get("colLineTotal"));
        ctx.setVariable("lines", lines);
        ctx.setVariable("subtotal", subtotal);
        ctx.setVariable("vatRate", vatRate);
        ctx.setVariable("vatAmount", vatAmount);
        ctx.setVariable("total", total);
        ctx.setVariable("subtotalExVatLabel", L.get("subtotalHt"));
        ctx.setVariable("vatLineLabel", vatLineLabel);
        ctx.setVariable("totalTtcLabel", L.get("totalTtc"));
        ctx.setVariable("footerNote", buildFooterNote(site, L));

        String html = pdfTemplateEngine.process("invoice", ctx);

        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ITextRenderer renderer = new ITextRenderer();
            renderer.setDocumentFromString(html, null);
            renderer.layout();
            renderer.createPDF(baos);
            renderer.finishPDF();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Impossible de générer le PDF : " + e.getMessage());
        }
    }

    /** Keeps the transaction ref readable on one footer line (Stripe cs_… ids are long). */
    private static String truncateRef(String ref) {
        String r = ref.trim();
        return r.length() <= 20 ? r : r.substring(0, 19) + "…";
    }

    private static String formatRatePlain(BigDecimal rate) {
        if (rate == null) {
            return "0";
        }
        return rate.stripTrailingZeros().toPlainString();
    }

    private static String formatOrderStatus(OrderStatus status, InvoicePdfLabels L) {
        if (status == null) {
            return "—";
        }
        return L.get("status." + status.name());
    }

    private static String formatPaymentStatus(Order order, Payment p, InvoicePdfLabels L) {
        if (p != null) {
            if (p.getStatus() == PaymentStatus.REFUNDED) {
                return L.get("pay.refunded");
            }
            if (p.getStatus() == PaymentStatus.SUCCEEDED) {
                return switch (p.getMethod()) {
                    case CASH -> L.get("pay.cash");
                    case POS_TERMINAL -> L.get("pay.pos");
                    case CARD -> L.get("pay.card");
                };
            }
        }
        if (order.getRefundDate() != null) {
            return L.get("pay.refunded");
        }
        if (order.getStatus() == OrderStatus.PAID || order.getStatus() == OrderStatus.DELIVERED) {
            return L.get("pay.paid");
        }
        return L.get("pay.pending");
    }

    private static void fillOptionalPaymentLines(Context ctx, Order order, Payment p, InvoicePdfLabels L) {
        if (p != null) {
            String meansText = null;
            if (p.getMethod() == PaymentMethod.CASH) {
                meansText = L.get("means.cash");
            } else if (p.getMethod() == PaymentMethod.POS_TERMINAL) {
                meansText = L.get("means.pos");
            } else if (p.getMethod() == PaymentMethod.CARD) {
                meansText = L.get("means.card");
            }
            ctx.setVariable("paymentMeansVisible", meansText != null);
            ctx.setVariable("paymentMeansText", meansText != null ? meansText : "");
            String ref = p.getProviderTxId();
            boolean hasRef = ref != null && !ref.isBlank();
            ctx.setVariable("paymentRefVisible", hasRef);
            ctx.setVariable("paymentRefText", hasRef ? truncateRef(ref) : "");
            return;
        }
        if (order.getStatus() == OrderStatus.PAID || order.getStatus() == OrderStatus.DELIVERED) {
            ctx.setVariable("paymentMeansVisible", true);
            ctx.setVariable("paymentMeansText", L.get("means.offline"));
            ctx.setVariable("paymentRefVisible", false);
            ctx.setVariable("paymentRefText", "");
            return;
        }
        if (order.getRefundDate() != null) {
            ctx.setVariable("paymentMeansVisible", true);
            ctx.setVariable("paymentMeansText", L.get("means.refund"));
            ctx.setVariable("paymentRefVisible", false);
            ctx.setVariable("paymentRefText", "");
            return;
        }
        ctx.setVariable("paymentMeansVisible", false);
        ctx.setVariable("paymentMeansText", "");
        ctx.setVariable("paymentRefVisible", false);
        ctx.setVariable("paymentRefText", "");
    }

    private GlobalSettings safeSettings() {
        try {
            return globalSettingsService.getSettingsEntity();
        } catch (Exception e) {
            GlobalSettings g = new GlobalSettings();
            g.setCompanyName("NHCWash");
            g.setContactEmail("hnsavyimana@gmail.com");
            g.setContactPhone("+32 465 13 41 83");
            g.setAddress("Avenue Dailly 111, 1030 Schaerbeek, Bruxelles");
            g.setVatNumber("BE 0000.000.000");
            g.setOpeningHoursDescription("");
            g.setSupportEmail("hnsavyimana@gmail.com");
            return g;
        }
    }

    private static String addressToHtml(String raw) {
        if (raw == null || raw.isBlank()) {
            return COMPANY_ADDRESS_HTML_FALLBACK;
        }
        return HtmlUtils.htmlEscape(raw).replace("\n", "<br/>");
    }

    private static String formatVatLine(String vat, InvoicePdfLabels L) {
        if (vat == null || vat.isBlank()) {
            return COMPANY_VAT_FALLBACK;
        }
        String t = vat.trim();
        String lower = t.toLowerCase();
        if (lower.contains("tva") || lower.contains("btw") || lower.contains("vat")
                || lower.contains("mwst") || lower.contains("ust")) {
            return HtmlUtils.htmlEscape(t);
        }
        return L.get("vatNoFallback") + " : " + HtmlUtils.htmlEscape(t);
    }

    private static String buildFooterNote(GlobalSettings site, InvoicePdfLabels L) {
        String name = site.getCompanyName() != null ? site.getCompanyName().trim() : "";
        String support = site.getSupportEmail() != null ? site.getSupportEmail().trim() : "";
        if (name.isEmpty()) {
            name = "NHCWash";
        }
        if (support.isEmpty()) {
            support = site.getContactEmail() != null ? site.getContactEmail().trim() : "";
        }
        String note = name + " — " + L.get("footerThanks");
        if (!support.isEmpty()) {
            note += " " + L.get("footerQuestions") + " " + support;
        }
        return note;
    }

    /** Line model exposed to Thymeleaf (getters used by OGNL). */
    public static final class InvoicePdfLine {
        private final String label;
        private final String unitLabel;
        private final int quantity;
        private final BigDecimal unitPrice;
        private final BigDecimal lineTotal;
        private final boolean fee;

        public InvoicePdfLine(String label, String unitLabel, int quantity, BigDecimal unitPrice,
                BigDecimal lineTotal, boolean fee) {
            this.label = label;
            this.unitLabel = unitLabel;
            this.quantity = quantity;
            this.unitPrice = unitPrice;
            this.lineTotal = lineTotal;
            this.fee = fee;
        }

        public String getLabel() {
            return label;
        }

        public String getUnitLabel() {
            return unitLabel;
        }

        /** True for the flat-rate delivery-fee line (rendered as a distinct row). */
        public boolean isFee() {
            return fee;
        }

        public int getQuantity() {
            return quantity;
        }

        public BigDecimal getUnitPrice() {
            return unitPrice;
        }

        public BigDecimal getLineTotal() {
            return lineTotal;
        }
    }
}
