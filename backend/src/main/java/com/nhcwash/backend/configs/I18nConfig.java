package com.nhcwash.backend.configs;

import java.util.List;
import java.util.Locale;

import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import com.nhcwash.backend.util.LanguagePreference;

/**
 * Langue des messages d'erreur renvoyés au client.
 *
 * <p>Le front envoie désormais l'en-tête {@code Accept-Language} sur chaque appel (voir
 * {@code frontend/src/lib/api.ts}), alimenté par la langue i18next active. C'est le mécanisme standard :
 * le paramètre {@code ?lang=} déjà présent sur quelques endpoints ne sert qu'à traduire le <i>contenu</i>
 * du catalogue (noms de services) et n'existe pas sur les routes qui produisent ces erreurs — connexion,
 * inscription, réservation de créneau.
 *
 * @see com.nhcwash.backend.util.Messages pour la résolution effective des clés
 */
@Configuration
public class I18nConfig {

    /** Les quatre langues du projet, dans l'ordre de préférence en cas d'égalité de qualité. */
    private static final List<Locale> SUPPORTED_LOCALES = List.of(
            Locale.FRENCH,
            Locale.ENGLISH,
            Locale.of("nl"),
            Locale.GERMAN);

    /**
     * Résout la langue à partir de {@code Accept-Language}, en la ramenant à la <b>langue par défaut du
     * site</b> si l'en-tête est absent ou demande une langue non gérée. Alimente {@code LocaleContextHolder},
     * lu par {@code Messages}.
     *
     * <p>Le défaut n'est plus figé sur le français : il suit le choix de l'administrateur dans
     * Multilinguisme. {@code getDefaultLocale()} est redéfini plutôt que passé à {@code setDefaultLocale},
     * car cette dernière fige la valeur à la construction du bean — un changement dans l'admin ne serait
     * alors pris en compte qu'au redémarrage. La redéfinition couvre les deux chemins de
     * {@code AcceptHeaderLocaleResolver} : en-tête absent, et en-tête présent mais non géré (« es »).
     *
     * <p>La lecture est un simple champ mémoire ({@link LanguagePreference#siteDefaultLocale()}), pas une
     * requête : ce resolver s'exécute sur chaque requête HTTP.
     */
    @Bean
    public LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver() {
            @Override
            public Locale getDefaultLocale() {
                return LanguagePreference.siteDefaultLocale();
            }
        };
        resolver.setSupportedLocales(SUPPORTED_LOCALES);
        return resolver;
    }

    /**
     * Branche la validation Bean sur le bundle de messages, pour que les annotations puissent référencer
     * une clé — forme {@code {ma.cle}} — au lieu d'un texte figé.
     *
     * <p>Corrige au passage un défaut existant : trois DTO d'inscription portaient
     * {@code @NotBlank(message = "error.phone.required")} <b>sans accolades</b>. Sans accolades, Hibernate
     * Validator traite la valeur comme un littéral : le formulaire affichait la chaîne brute
     * « error.phone.required » à l'utilisateur, dans toutes les langues.
     */
    @Bean
    public LocalValidatorFactoryBean validator(MessageSource messageSource) {
        LocalValidatorFactoryBean validatorFactory = new LocalValidatorFactoryBean();
        validatorFactory.setValidationMessageSource(messageSource);
        return validatorFactory;
    }
}
