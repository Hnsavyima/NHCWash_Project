package com.nhcwash.backend.util;

import java.util.Locale;

/**
 * Normalizes UI / API language codes to persisted uppercase codes (FR, EN, NL, DE).
 *
 * <p>Détient aussi la <b>langue par défaut du site</b> — celle que l'administrateur choisit dans
 * Multilinguisme (colonne {@code site_languages.is_default}). C'est la valeur de repli utilisée quand
 * aucune langue plus précise n'est connue : destinataire d'e-mail sans préférence, facture sans langue
 * de commande, requête HTTP sans en-tête {@code Accept-Language}.
 *
 * <p>Pourquoi un champ statique plutôt qu'une injection Spring : {@link #normalize(String)} est appelé
 * depuis une vingtaine d'emplacements, dont l'entité {@code User} (qui ne peut pas recevoir de bean).
 * La valeur est publiée une fois au démarrage puis à chaque changement dans l'admin par
 * {@code SiteLanguageDefaultProvider} — elle n'est jamais relue en base ici, donc aucun envoi d'e-mail
 * ne déclenche de requête. Tant que rien n'a été publié (tests unitaires), le repli reste {@code FR},
 * ce qui préserve le comportement historique.
 *
 * @see com.nhcwash.backend.services.SiteLanguageDefaultProvider
 */
public final class LanguagePreference {

    /** Repli tant que {@code SiteLanguageDefaultProvider} n'a pas publié la valeur de la base. */
    private static final String BOOTSTRAP_DEFAULT = "FR";

    private static volatile String siteDefault = BOOTSTRAP_DEFAULT;

    private LanguagePreference() {
    }

    /**
     * Publie la langue par défaut du site. Une valeur inconnue est ignorée (la précédente est conservée)
     * plutôt que de ramener silencieusement le site au français.
     */
    public static void setSiteDefault(String raw) {
        String strict = strictNormalize(raw);
        if (strict != null) {
            siteDefault = strict;
        }
    }

    /** Langue par défaut du site, en code persisté (FR, EN, NL, DE). */
    public static String siteDefault() {
        return siteDefault;
    }

    /** Langue par défaut du site sous forme de {@link Locale}, pour la résolution des messages d'erreur. */
    public static Locale siteDefaultLocale() {
        return switch (siteDefault) {
            case "EN" -> Locale.ENGLISH;
            case "NL" -> Locale.of("nl");
            case "DE" -> Locale.GERMAN;
            default -> Locale.FRENCH;
        };
    }

    /** Remet le repli d'amorçage — réservé aux tests, pour ne pas laisser fuiter un état entre classes. */
    public static void resetSiteDefaultForTests() {
        siteDefault = BOOTSTRAP_DEFAULT;
    }

    public static String normalize(String raw) {
        String strict = strictNormalize(raw);
        return strict != null ? strict : siteDefault;
    }

    /** Reconnaît un code géré, ou {@code null} : c'est l'appelant qui décide du repli. */
    private static String strictNormalize(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String u = trimmed.toUpperCase(Locale.ROOT);
        if ("EN".equals(u) || "ENGLISH".equals(u)) {
            return "EN";
        }
        if ("NL".equals(u) || "NL-BE".equals(u) || "NL-NL".equals(u)) {
            return "NL";
        }
        if ("DE".equals(u) || "GERMAN".equals(u) || "DE-DE".equals(u) || "DE-AT".equals(u) || "DE-CH".equals(u)) {
            return "DE";
        }
        if ("FR".equals(u) || "FR-BE".equals(u) || "FR-FR".equals(u)) {
            return "FR";
        }
        String two = u.length() >= 2 ? u.substring(0, 2) : u;
        if ("EN".equals(two)) {
            return "EN";
        }
        if ("NL".equals(two)) {
            return "NL";
        }
        if ("DE".equals(two)) {
            return "DE";
        }
        if ("FR".equals(two)) {
            return "FR";
        }
        return null;
    }

    /** Thymeleaf template suffix: fr, en, nl, de */
    public static String templateSuffix(String stored) {
        String n = normalize(stored);
        if ("EN".equals(n)) {
            return "en";
        }
        if ("NL".equals(n)) {
            return "nl";
        }
        if ("DE".equals(n)) {
            return "de";
        }
        return "fr";
    }
}
