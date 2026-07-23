package com.nhcwash.backend.services;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Per-language label set for the invoice PDF. The invoice's stored language selects the bundle, so a
 * re-download always renders in the language snapshotted at creation (fr/en/nl/de; unknown → fr).
 * VAT wording stays legally consistent per language (TVA / VAT / BTW / MwSt.).
 */
public final class InvoicePdfLabels {

    private final String lang;
    private final Map<String, String> m;
    private final Locale locale;

    private InvoicePdfLabels(String lang, Map<String, String> m, Locale locale) {
        this.lang = lang;
        this.m = m;
        this.locale = locale;
    }

    public String get(String key) {
        return m.getOrDefault(key, "");
    }

    public Locale locale() {
        return locale;
    }

    public DateTimeFormatter longDateFormatter() {
        String pattern = "de".equals(lang) ? "dd. MMMM yyyy" : "dd MMMM yyyy";
        return DateTimeFormatter.ofPattern(pattern, locale);
    }

    /** Unit label for a billing unit snapshot (PER_KG/PER_ITEM/FLAT); empty for FLAT/unknown. */
    public String unitLabel(String pricingUnit) {
        if (pricingUnit == null) {
            return "";
        }
        return m.getOrDefault("unit." + pricingUnit, "");
    }

    public static InvoicePdfLabels of(String rawLang) {
        String lang = normalize(rawLang);
        return new InvoicePdfLabels(lang, BUNDLES.get(lang), LOCALES.get(lang));
    }

    private static String normalize(String lang) {
        if (lang == null) {
            return "fr";
        }
        String l = lang.trim().toLowerCase(Locale.ROOT);
        if (l.length() > 2) {
            l = l.substring(0, 2);
        }
        return BUNDLES.containsKey(l) ? l : "fr";
    }

    private static final Map<String, Locale> LOCALES = Map.of(
            "fr", Locale.forLanguageTag("fr-BE"),
            "en", Locale.ENGLISH,
            "nl", Locale.forLanguageTag("nl-BE"),
            "de", Locale.GERMAN);

    private static final Map<String, Map<String, String>> BUNDLES = new HashMap<>();

    static {
        BUNDLES.put("fr", frBundle());
        BUNDLES.put("en", enBundle());
        BUNDLES.put("nl", nlBundle());
        BUNDLES.put("de", deBundle());
    }

    private static Map<String, String> base() {
        return new HashMap<>();
    }

    private static Map<String, String> frBundle() {
        Map<String, String> m = base();
        m.put("documentTitle", "FACTURE");
        m.put("tagline", "Pressing & blanchisserie");
        m.put("billTo", "Facturé à");
        m.put("metaOrder", "Commande");
        m.put("metaDate", "Date");
        m.put("metaStatus", "Statut commande");
        m.put("metaPayment", "Paiement");
        m.put("metaPaymentMeans", "Moyen de paiement");
        m.put("metaPaymentRef", "Réf. transaction");
        m.put("metaIssued", "Émis le");
        m.put("linesSection", "Détail des prestations");
        m.put("colService", "Service");
        m.put("colUnitLabel", "Unité");
        m.put("colQty", "Qté");
        m.put("colUnitPrice", "Prix unit.");
        m.put("colLineTotal", "Total");
        m.put("subtotalHt", "Sous-total HT");
        m.put("totalTtc", "Total TTC");
        m.put("vatWord", "TVA");
        m.put("footerThanks", "Merci de votre confiance.");
        m.put("footerQuestions", "Questions :");
        m.put("vatNoFallback", "N° TVA");
        m.put("status.PENDING", "En attente");
        m.put("status.PAID", "Payée");
        m.put("status.RECEIVED", "Reçue");
        m.put("status.PROCESSING", "En traitement");
        m.put("status.READY", "Prête");
        m.put("status.DELIVERED", "Livrée");
        m.put("status.CANCELLED", "Annulée");
        m.put("pay.refunded", "Remboursé");
        m.put("pay.cash", "Payé — espèces (sur place)");
        m.put("pay.pos", "Payé — terminal CB (sur place)");
        m.put("pay.card", "Payé — carte (en ligne)");
        m.put("pay.paid", "Payée");
        m.put("pay.pending", "En attente");
        m.put("means.cash", "Paiement manuel / espèces");
        m.put("means.pos", "Paiement manuel / terminal CB");
        m.put("means.card", "Carte bancaire (paiement en ligne)");
        m.put("means.offline", "Encaissement enregistré (hors ligne)");
        m.put("means.refund", "Remboursement enregistré");
        m.put("unit.PER_KG", "kg");
        m.put("unit.PER_ITEM", "pièce");
        m.put("unit.FLAT", "—");
        return m;
    }

    private static Map<String, String> enBundle() {
        Map<String, String> m = base();
        m.put("documentTitle", "INVOICE");
        m.put("tagline", "Dry cleaning & laundry");
        m.put("billTo", "Billed to");
        m.put("metaOrder", "Order");
        m.put("metaDate", "Date");
        m.put("metaStatus", "Order status");
        m.put("metaPayment", "Payment");
        m.put("metaPaymentMeans", "Payment method");
        m.put("metaPaymentRef", "Transaction ref.");
        m.put("metaIssued", "Issued on");
        m.put("linesSection", "Service details");
        m.put("colService", "Service");
        m.put("colUnitLabel", "Unit");
        m.put("colQty", "Qty");
        m.put("colUnitPrice", "Unit price");
        m.put("colLineTotal", "Total");
        m.put("subtotalHt", "Subtotal excl. VAT");
        m.put("totalTtc", "Total incl. VAT");
        m.put("vatWord", "VAT");
        m.put("footerThanks", "Thank you for your trust.");
        m.put("footerQuestions", "Questions:");
        m.put("vatNoFallback", "VAT no.");
        m.put("status.PENDING", "Pending");
        m.put("status.PAID", "Paid");
        m.put("status.RECEIVED", "Received");
        m.put("status.PROCESSING", "Processing");
        m.put("status.READY", "Ready");
        m.put("status.DELIVERED", "Delivered");
        m.put("status.CANCELLED", "Cancelled");
        m.put("pay.refunded", "Refunded");
        m.put("pay.cash", "Paid — cash (in store)");
        m.put("pay.pos", "Paid — card terminal (in store)");
        m.put("pay.card", "Paid — card (online)");
        m.put("pay.paid", "Paid");
        m.put("pay.pending", "Pending");
        m.put("means.cash", "Manual payment / cash");
        m.put("means.pos", "Manual payment / card terminal");
        m.put("means.card", "Bank card (online payment)");
        m.put("means.offline", "Payment recorded (offline)");
        m.put("means.refund", "Refund recorded");
        m.put("unit.PER_KG", "kg");
        m.put("unit.PER_ITEM", "piece");
        m.put("unit.FLAT", "—");
        return m;
    }

    private static Map<String, String> nlBundle() {
        Map<String, String> m = base();
        m.put("documentTitle", "FACTUUR");
        m.put("tagline", "Stomerij & wasserij");
        m.put("billTo", "Gefactureerd aan");
        m.put("metaOrder", "Bestelling");
        m.put("metaDate", "Datum");
        m.put("metaStatus", "Bestelstatus");
        m.put("metaPayment", "Betaling");
        m.put("metaPaymentMeans", "Betaalmiddel");
        m.put("metaPaymentRef", "Transactieref.");
        m.put("metaIssued", "Uitgegeven op");
        m.put("linesSection", "Detail van de diensten");
        m.put("colService", "Dienst");
        m.put("colUnitLabel", "Eenheid");
        m.put("colQty", "Aantal");
        m.put("colUnitPrice", "Eenheidsprijs");
        m.put("colLineTotal", "Totaal");
        m.put("subtotalHt", "Subtotaal excl. btw");
        m.put("totalTtc", "Totaal incl. btw");
        m.put("vatWord", "BTW");
        m.put("footerThanks", "Bedankt voor uw vertrouwen.");
        m.put("footerQuestions", "Vragen:");
        m.put("vatNoFallback", "Btw-nr.");
        m.put("status.PENDING", "In afwachting");
        m.put("status.PAID", "Betaald");
        m.put("status.RECEIVED", "Ontvangen");
        m.put("status.PROCESSING", "In behandeling");
        m.put("status.READY", "Klaar");
        m.put("status.DELIVERED", "Geleverd");
        m.put("status.CANCELLED", "Geannuleerd");
        m.put("pay.refunded", "Terugbetaald");
        m.put("pay.cash", "Betaald — contant (ter plaatse)");
        m.put("pay.pos", "Betaald — kaartterminal (ter plaatse)");
        m.put("pay.card", "Betaald — kaart (online)");
        m.put("pay.paid", "Betaald");
        m.put("pay.pending", "In afwachting");
        m.put("means.cash", "Handmatige betaling / contant");
        m.put("means.pos", "Handmatige betaling / kaartterminal");
        m.put("means.card", "Bankkaart (online betaling)");
        m.put("means.offline", "Betaling geregistreerd (offline)");
        m.put("means.refund", "Terugbetaling geregistreerd");
        m.put("unit.PER_KG", "kg");
        m.put("unit.PER_ITEM", "stuk");
        m.put("unit.FLAT", "—");
        return m;
    }

    private static Map<String, String> deBundle() {
        Map<String, String> m = base();
        m.put("documentTitle", "RECHNUNG");
        m.put("tagline", "Textilreinigung & Wäscherei");
        m.put("billTo", "Rechnung an");
        m.put("metaOrder", "Bestellung");
        m.put("metaDate", "Datum");
        m.put("metaStatus", "Bestellstatus");
        m.put("metaPayment", "Zahlung");
        m.put("metaPaymentMeans", "Zahlungsmittel");
        m.put("metaPaymentRef", "Transaktionsref.");
        m.put("metaIssued", "Ausgestellt am");
        m.put("linesSection", "Leistungsübersicht");
        m.put("colService", "Leistung");
        m.put("colUnitLabel", "Einheit");
        m.put("colQty", "Menge");
        m.put("colUnitPrice", "Einzelpreis");
        m.put("colLineTotal", "Summe");
        m.put("subtotalHt", "Nettobetrag");
        m.put("totalTtc", "Gesamtbetrag");
        m.put("vatWord", "MwSt.");
        m.put("footerThanks", "Vielen Dank für Ihr Vertrauen.");
        m.put("footerQuestions", "Fragen:");
        m.put("vatNoFallback", "USt-IdNr.");
        m.put("status.PENDING", "Ausstehend");
        m.put("status.PAID", "Bezahlt");
        m.put("status.RECEIVED", "Erhalten");
        m.put("status.PROCESSING", "In Bearbeitung");
        m.put("status.READY", "Fertig");
        m.put("status.DELIVERED", "Geliefert");
        m.put("status.CANCELLED", "Storniert");
        m.put("pay.refunded", "Erstattet");
        m.put("pay.cash", "Bezahlt — bar (vor Ort)");
        m.put("pay.pos", "Bezahlt — Kartenterminal (vor Ort)");
        m.put("pay.card", "Bezahlt — Karte (online)");
        m.put("pay.paid", "Bezahlt");
        m.put("pay.pending", "Ausstehend");
        m.put("means.cash", "Manuelle Zahlung / bar");
        m.put("means.pos", "Manuelle Zahlung / Kartenterminal");
        m.put("means.card", "Bankkarte (Online-Zahlung)");
        m.put("means.offline", "Zahlung erfasst (offline)");
        m.put("means.refund", "Erstattung erfasst");
        m.put("unit.PER_KG", "kg");
        m.put("unit.PER_ITEM", "Stück");
        m.put("unit.FLAT", "—");
        return m;
    }
}
