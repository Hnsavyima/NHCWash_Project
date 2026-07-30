package com.nhcwash.backend.util;

import java.util.Locale;
import java.util.Set;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * Résolution des messages d'erreur destinés au client final, dans sa langue.
 *
 * <p>Les messages du back-end étaient jusqu'ici des littéraux français : une interface en néerlandais
 * affichait « Email ou mot de passe incorrect ». Les clés sont désormais résolues depuis
 * {@code messages*.properties} selon la langue de la requête.
 *
 * <p><b>Périmètre.</b> Seuls les messages réellement montrés à un client final sont traduits
 * (authentification, règles de commande, réservation de créneaux, avis, mots de passe, contact). Les
 * messages d'erreur des chemins réservés au personnel — replanification d'un rendez-vous par un employé,
 * back-office administrateur, sauvegardes — restent en français : leurs destinataires sont
 * francophones et les traduire élargirait la surface de changement sans bénéfice pour l'utilisateur.
 *
 * <p><b>Pourquoi une {@link MessageSource} interne plutôt qu'une injection Spring.</b> Ces messages sont
 * construits au cœur des services. Injecter une {@code MessageSource} ajouterait une dépendance à des
 * classes qui en comptent déjà beaucoup ({@code OrderService} en a neuf) et casserait les tests unitaires
 * Mockito existants, qui instancient ces services sans contexte Spring. Ici, le bundle est chargé depuis
 * le classpath : la résolution fonctionne à l'identique dans l'application et dans un test unitaire nu.
 *
 * <p>La langue provient de {@link LocaleContextHolder}, alimenté à chaque requête par le
 * {@code LocaleResolver} déclaré dans {@code I18nConfig} à partir de l'en-tête {@code Accept-Language}.
 * Hors requête HTTP (tâche planifiée, test unitaire) ou pour une langue non gérée, on retombe
 * explicitement sur le français — le comportement historique, inchangé.
 */
public final class Messages {

    /** Langues du projet, alignées sur les quatre locales du front. */
    private static final Set<String> SUPPORTED = Set.of("fr", "en", "nl", "de");

    /** Langue de repli : celle du bundle par défaut {@code messages.properties}. */
    private static final Locale DEFAULT_LOCALE = Locale.FRENCH;

    private static final MessageSource MESSAGE_SOURCE = createMessageSource();

    private Messages() {
        // classe utilitaire statique
    }

    private static MessageSource createMessageSource() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        // Sans cela, une locale inconnue emprunterait la langue du système d'exploitation du serveur :
        // le repli doit être le français du projet, pas celui de la machine.
        source.setFallbackToSystemLocale(false);
        // Une clé absente doit être visible en test plutôt que silencieusement remplacée par la clé brute.
        source.setUseCodeAsDefaultMessage(false);
        return source;
    }

    /** Message traduit dans la langue de la requête courante, avec paramètres positionnels {@code {0}, {1}…}. */
    public static String get(String key, Object... args) {
        return MESSAGE_SOURCE.getMessage(key, args, currentLocale());
    }

    /**
     * Message traduit dans une langue imposée — utile pour les tests et les envois différés.
     *
     * <p>Nom distinct de {@link #get(String, Object...)} plutôt qu'une surcharge : un appel
     * {@code get(null, "cle")} correspondrait aux deux signatures et ne compilerait pas.
     */
    public static String getFor(Locale locale, String key, Object... args) {
        return MESSAGE_SOURCE.getMessage(key, args, supportedOrDefault(locale));
    }

    /** Langue de la requête en cours, ramenée au français si elle n'est pas gérée. */
    public static Locale currentLocale() {
        // On interroge le CONTEXTE, pas LocaleContextHolder.getLocale() : hors requête HTTP ce dernier
        // renvoie la locale par défaut de la JVM. Sur un serveur configuré en anglais, un message émis
        // depuis une tâche planifiée sortirait alors en anglais au lieu du français attendu.
        LocaleContext context = LocaleContextHolder.getLocaleContext();
        return supportedOrDefault(context != null ? context.getLocale() : null);
    }

    private static Locale supportedOrDefault(Locale candidate) {
        if (candidate == null) {
            return DEFAULT_LOCALE;
        }
        String language = candidate.getLanguage();
        return SUPPORTED.contains(language) ? Locale.of(language) : DEFAULT_LOCALE;
    }
}
