package com.nhcwash.backend.services;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.xhtmlrenderer.pdf.ITextRenderer;

import com.nhcwash.backend.services.InvoicePdfService.InvoicePdfLine;

/**
 * Renders the real invoice template through the actual PDF pipeline (Thymeleaf + Flying Saucer),
 * with no Spring context or DB, to prove the redesigned template produces a valid PDF in every
 * supported language (catches malformed XHTML, unsupported CSS that throws, locale number formatting).
 */
class InvoicePdfTemplateRenderTest {

    private SpringTemplateEngine engine() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/pdf/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(false);
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }

    @Test
    void rendersValidPdfInEveryLanguage() throws Exception {
        SpringTemplateEngine engine = engine();
        for (String lang : List.of("fr", "en", "nl", "de")) {
            byte[] pdf = render(engine, lang);
            assertTrue(pdf.length > 1000, "PDF should be non-trivial for lang=" + lang);
            String header = new String(pdf, 0, 5, StandardCharsets.ISO_8859_1);
            assertTrue(header.startsWith("%PDF"), "Output should be a real PDF for lang=" + lang + " (got: " + header + ")");
        }
    }

    private byte[] render(SpringTemplateEngine engine, String lang) throws Exception {
        InvoicePdfLabels L = InvoicePdfLabels.of(lang);
        Context ctx = new Context(L.locale());

        ctx.setVariable("companyName", "NHCWash");
        ctx.setVariable("tagline", L.get("tagline"));
        ctx.setVariable("companyAddressHtml", "Avenue Dailly 111, 1030 Schaerbeek<br/>Belgique");
        ctx.setVariable("companyVat", "BE 0123.456.789");
        ctx.setVariable("documentTitle", L.get("documentTitle"));
        ctx.setVariable("invoiceNumber", "INV-42");
        ctx.setVariable("orderRef", "CMD-042");
        ctx.setVariable("issuedAt", "22/07/2026 10:30");
        ctx.setVariable("orderDateStr", "22 " + lang + " 2026");
        ctx.setVariable("customerName", "Nadia Client");
        ctx.setVariable("customerEmail", "nadia@example.com");
        ctx.setVariable("billToLabel", L.get("billTo"));
        ctx.setVariable("metaOrderRefLabel", L.get("metaOrder"));
        ctx.setVariable("metaDateLabel", L.get("metaDate"));
        ctx.setVariable("metaStatusLabel", L.get("metaStatus"));
        ctx.setVariable("metaPaymentLabel", L.get("metaPayment"));
        ctx.setVariable("metaPaymentMeansLabel", L.get("metaPaymentMeans"));
        ctx.setVariable("metaPaymentRefLabel", L.get("metaPaymentRef"));
        ctx.setVariable("metaIssuedLabel", L.get("metaIssued"));
        ctx.setVariable("orderStatusLabel", L.get("status.PAID"));
        ctx.setVariable("paymentStatusLabel", L.get("pay.card"));
        ctx.setVariable("paymentMeansVisible", true);
        ctx.setVariable("paymentMeansText", L.get("means.card"));
        ctx.setVariable("paymentRefVisible", true);
        ctx.setVariable("paymentRefText", "cs_test_1234567890…");
        ctx.setVariable("linesSectionLabel", L.get("linesSection"));
        ctx.setVariable("colService", L.get("colService"));
        ctx.setVariable("colUnitLabel", L.get("colUnitLabel"));
        ctx.setVariable("colQty", L.get("colQty"));
        ctx.setVariable("colUnit", L.get("colUnitPrice"));
        ctx.setVariable("colLineTotal", L.get("colLineTotal"));
        ctx.setVariable("lines", List.of(
                new InvoicePdfLine("Linge lavé, séché, plié", L.unitLabel("PER_KG"), 6, new BigDecimal("5.00"), new BigDecimal("30.00"), false),
                new InvoicePdfLine("Chemise lavée et repassée", L.unitLabel("PER_ITEM"), 3, new BigDecimal("3.50"), new BigDecimal("10.50"), false),
                new InvoicePdfLine("Frais de livraison", L.unitLabel("FLAT"), 1, new BigDecimal("5.00"), new BigDecimal("5.00"), true)));
        ctx.setVariable("subtotal", new BigDecimal("37.60"));
        ctx.setVariable("vatRate", new BigDecimal("21"));
        ctx.setVariable("vatAmount", new BigDecimal("7.90"));
        ctx.setVariable("total", new BigDecimal("45.50"));
        ctx.setVariable("subtotalExVatLabel", L.get("subtotalHt"));
        ctx.setVariable("vatLineLabel", L.get("vatWord") + " (21 %)");
        ctx.setVariable("totalTtcLabel", L.get("totalTtc"));
        ctx.setVariable("footerNote", "NHCWash — " + L.get("footerThanks") + " " + L.get("footerQuestions") + " hnsavyimana@gmail.com");

        String html = engine.process("invoice", ctx);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString(html, null);
        renderer.layout();
        renderer.createPDF(baos);
        renderer.finishPDF();
        return baos.toByteArray();
    }
}
