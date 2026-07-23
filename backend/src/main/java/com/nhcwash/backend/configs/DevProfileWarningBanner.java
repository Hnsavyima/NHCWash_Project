package com.nhcwash.backend.configs;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Avertissement de démarrage affiché lorsque le profil {@code dev} est actif.
 *
 * <p>Le profil actif vaut {@code dev} par DÉFAUT ({@code application.properties}), et ce profil
 * déclenche {@link DevDataSeeder}, qui crée des comptes staff dont les mots de passe sont connus et
 * versionnés dans le code. Un démarrage en production sans {@code SPRING_PROFILES_ACTIVE=prod}
 * créerait donc silencieusement ces comptes : cette bannière rend la situation impossible à manquer
 * dans les logs.</p>
 *
 * <p>Le bean n'existe pas hors du profil {@code dev} : en production, aucune trace, aucun coût. Il
 * ne modifie ni le profil par défaut ni la logique de seeding — il ne fait qu'avertir. Les mots de
 * passe ne sont jamais journalisés, seulement les identifiants concernés.</p>
 *
 * <p>Écoute {@link ApplicationReadyEvent} (et non {@code CommandLineRunner}) pour être émis en toute
 * fin de démarrage, une fois le bruit d'initialisation passé.</p>
 */
@Component
@Profile("dev")
@Slf4j
public class DevProfileWarningBanner implements ApplicationListener<ApplicationReadyEvent> {

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        log.warn("""

                ================================================================================
                ==                                                                            ==
                ==   PROFIL "dev" ACTIF — NE JAMAIS UTILISER EN PRODUCTION                    ==
                ==                                                                            ==
                ==   Des comptes de test aux mots de passe CONNUS (présents en clair dans     ==
                ==   le code source) ont été créés automatiquement par DevDataSeeder :        ==
                ==                                                                            ==
                ==       - admin@nhcwash.be      (ROLE_ADMIN)                                 ==
                ==       - employee@nhcwash.be   (ROLE_EMPLOYEE)                              ==
                ==                                                                            ==
                ==   Le catalogue de services et des créneaux de démonstration ont également  ==
                ==   été seedés.                                                              ==
                ==                                                                            ==
                ==   Pour un déploiement réel, démarrer avec :                                ==
                ==       SPRING_PROFILES_ACTIVE=prod                                          ==
                ==   Ces comptes ne seront alors jamais créés.                                ==
                ==                                                                            ==
                ================================================================================
                """);
    }
}
