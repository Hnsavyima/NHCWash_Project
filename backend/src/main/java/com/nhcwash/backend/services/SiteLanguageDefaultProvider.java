package com.nhcwash.backend.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nhcwash.backend.models.entities.SiteLanguage;
import com.nhcwash.backend.repositories.SiteLanguageRepository;
import com.nhcwash.backend.util.LanguagePreference;

import lombok.RequiredArgsConstructor;

/**
 * Publie la langue par défaut du site ({@code site_languages.is_default}) vers {@link LanguagePreference}.
 *
 * <p><b>Mise en cache.</b> La valeur est lue en base à deux moments seulement : au démarrage de
 * l'application, et à chaque écriture de l'administrateur (activation/désactivation d'une langue,
 * changement de défaut). Entre ces moments, elle vit dans un champ {@code volatile} statique.
 * Les chemins de lecture — chaque e-mail transactionnel, chaque facture, chaque requête HTTP sans
 * {@code Accept-Language} — ne déclenchent donc <b>aucune requête SQL</b> : ils lisent un champ mémoire.
 * C'est le point important, car {@code LanguagePreference.normalize} est appelé des dizaines de fois
 * par envoi d'e-mail.
 *
 * <p>Le rafraîchissement est délibérément déclenché par l'écriture (« push ») plutôt que par une
 * expiration temporelle : le changement est donc immédiat côté serveur, sans fenêtre d'incohérence
 * pendant laquelle une facture partirait dans l'ancienne langue.
 *
 * <p>Si la base est injoignable au démarrage, l'échec est journalisé et le repli d'amorçage ({@code FR})
 * reste en place : l'application démarre quand même.
 */
@Service
@RequiredArgsConstructor
public class SiteLanguageDefaultProvider {

    private static final Logger log = LoggerFactory.getLogger(SiteLanguageDefaultProvider.class);

    private final SiteLanguageRepository siteLanguageRepository;

    /** Après le seed initial (ApplicationRunner @Order(50)), donc la table est peuplée. */
    @EventListener(ApplicationReadyEvent.class)
    public void publishOnStartup() {
        refresh();
    }

    /**
     * Relit {@code is_default} et republie la valeur. Appelé après chaque écriture de l'admin.
     */
    @Transactional(readOnly = true)
    public void refresh() {
        try {
            String code = siteLanguageRepository.findFirstByDefaultLanguageTrueOrderBySortOrderAsc()
                    .map(SiteLanguage::getCode)
                    .orElse(null);
            if (code == null) {
                log.warn("Aucune langue marquée par défaut dans site_languages : repli sur {}",
                        LanguagePreference.siteDefault());
                return;
            }
            LanguagePreference.setSiteDefault(code);
            log.info("Langue par défaut du site : {}", LanguagePreference.siteDefault());
        } catch (Exception e) {
            log.warn("Lecture de la langue par défaut impossible, repli sur {} : {}",
                    LanguagePreference.siteDefault(), e.getMessage());
        }
    }

    /** Code langue par défaut en minuscules ({@code fr}, {@code en}, {@code nl}, {@code de}). */
    public String defaultCode() {
        return LanguagePreference.templateSuffix(LanguagePreference.siteDefault());
    }
}
