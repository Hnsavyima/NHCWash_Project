package com.nhcwash.backend.configs;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Single source of truth for the seeded catalogue's EN/NL/DE translations, keyed by the French base
 * name (French lives in the entity's base field). Used both by {@code DevDataSeeder} (fresh seed) and
 * {@code SystemServiceInitializer} (idempotent backfill for existing DBs) so the two never diverge.
 */
public final class CatalogTranslations {

    private CatalogTranslations() {
    }

    /** name + description translation maps for one service. */
    public record ServiceTr(Map<String, String> name, Map<String, String> description) {
    }

    private static Map<String, String> tr(String en, String nl, String de) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("en", en);
        m.put("nl", nl);
        m.put("de", de);
        return m;
    }

    /** Defensive copy so each entity gets its own mutable map. */
    public static Map<String, String> copy(Map<String, String> src) {
        return src == null ? null : new LinkedHashMap<>(src);
    }

    private static final Map<String, ServiceTr> SERVICES = new LinkedHashMap<>();
    private static final Map<String, Map<String, String>> CATEGORIES = new LinkedHashMap<>();

    static {
        CATEGORIES.put("Linge au kilo", tr("Laundry by the kilo", "Was per kilo", "Wäsche nach Kilo"));
        CATEGORIES.put("Pressing à la pièce", tr("Dry cleaning per item", "Stomerij per stuk", "Reinigung pro Stück"));
        CATEGORIES.put("Options", tr("Options", "Opties", "Optionen"));

        SERVICES.put("Linge lavé, séché, plié", new ServiceTr(
                tr("Washed, dried, folded laundry", "Gewassen, gedroogd, gevouwen was", "Gewaschene, getrocknete, gefaltete Wäsche"),
                tr("Washing, drying and folding of your everyday laundry.", "Wassen, drogen en vouwen van uw dagelijkse was.", "Waschen, Trocknen und Falten Ihrer Alltagswäsche.")));
        SERVICES.put("Linge lavé, repassé, plié", new ServiceTr(
                tr("Washed, ironed, folded laundry", "Gewassen, gestreken, gevouwen was", "Gewaschene, gebügelte, gefaltete Wäsche"),
                tr("Washing, careful ironing then folding.", "Wassen, zorgvuldig strijken en vouwen.", "Waschen, sorgfältiges Bügeln und Falten.")));
        SERVICES.put("Repassage seul", new ServiceTr(
                tr("Ironing only", "Alleen strijken", "Nur Bügeln"),
                tr("Ironing of your already-clean laundry.", "Strijken van uw reeds schone was.", "Bügeln Ihrer bereits sauberen Wäsche.")));
        SERVICES.put("Linge de maison (draps, housses)", new ServiceTr(
                tr("Household linen (sheets, covers)", "Huishoudlinnen (lakens, hoezen)", "Haushaltswäsche (Laken, Bezüge)"),
                tr("Sheets, duvet covers and bed linen.", "Lakens, dekbedovertrekken en beddengoed.", "Laken, Bettbezüge und Bettwäsche.")));
        SERVICES.put("Chemise lavée et repassée", new ServiceTr(
                tr("Washed and ironed shirt", "Gewassen en gestreken hemd", "Gewaschenes und gebügeltes Hemd"),
                tr("Washing and ironing per item.", "Wassen en strijken per stuk.", "Waschen und Bügeln pro Stück.")));
        SERVICES.put("Nettoyage à sec — pantalon/jupe", new ServiceTr(
                tr("Dry cleaning — trousers/skirt", "Stomen — broek/rok", "Reinigung — Hose/Rock"),
                tr("Dry cleaning of trousers and skirts.", "Stomen van broeken en rokken.", "Chemische Reinigung von Hosen und Röcken.")));
        SERVICES.put("Nettoyage à sec — costume 2 pcs", new ServiceTr(
                tr("Dry cleaning — 2-piece suit", "Stomen — pak (2-delig)", "Reinigung — Anzug (2-teilig)"),
                tr("Dry cleaning of jacket + trousers.", "Stomen van vest + broek.", "Reinigung von Jacke + Hose.")));
        SERVICES.put("Nettoyage à sec — manteau/robe", new ServiceTr(
                tr("Dry cleaning — coat/dress", "Stomen — jas/jurk", "Reinigung — Mantel/Kleid"),
                tr("Dry cleaning of coats and dresses.", "Stomen van jassen en jurken.", "Reinigung von Mänteln und Kleidern.")));
        SERVICES.put("Couette synthétique", new ServiceTr(
                tr("Synthetic duvet", "Synthetisch dekbed", "Synthetische Bettdecke"),
                tr("Cleaning of synthetic-fibre duvets.", "Reiniging van dekbedden met synthetische vezels.", "Reinigung von Bettdecken aus Synthetikfasern.")));
        SERVICES.put("Couette plumes", new ServiceTr(
                tr("Down duvet", "Donzen dekbed", "Daunendecke"),
                tr("Cleaning of down/feather duvets.", "Reiniging van donzen/veren dekbedden.", "Reinigung von Daunen-/Federbettdecken.")));
        SERVICES.put("Frais de livraison", new ServiceTr(
                tr("Delivery fee", "Bezorgkosten", "Liefergebühr"),
                tr("Delivery fee applied automatically to the order.", "Bezorgkosten automatisch toegepast op de bestelling.", "Automatisch auf die Bestellung angewendete Liefergebühr.")));
        SERVICES.put("Option Express 24h", new ServiceTr(
                tr("Express option 24h", "Express-optie 24u", "Express-Option 24 Std."),
                tr("Priority handling: delivery possible 24h after pickup.", "Prioritaire behandeling: levering mogelijk 24u na ophaling.", "Vorrangige Bearbeitung: Lieferung 24 Std. nach der Abholung möglich.")));
    }

    /** Service translations for a French base name, or null if unknown. Maps are fresh copies. */
    public static ServiceTr serviceByFrenchName(String frenchName) {
        ServiceTr t = SERVICES.get(frenchName);
        return t == null ? null : new ServiceTr(copy(t.name()), copy(t.description()));
    }

    /** Category name translations for a French base name, or null if unknown. Fresh copy. */
    public static Map<String, String> categoryByFrenchName(String frenchName) {
        return copy(CATEGORIES.get(frenchName));
    }
}
