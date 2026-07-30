package com.nhcwash.backend.configs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.util.Messages;

/**
 * Les messages d'erreur destinés au client suivent la langue de la requête.
 *
 * <p>Régression visée : l'interface en néerlandais affichait « Email ou mot de passe incorrect » et
 * l'interface en anglais « L'email est déjà utilisé ! ». Les messages étaient des littéraux français
 * dans le code, quelle que soit la langue demandée.
 *
 * <p>Le contrôleur-fixture rejoue le chemin d'échec de connexion : même code, deux en-têtes
 * {@code Accept-Language} différents, deux messages différents — et le {@code ProblemDetail} produit par
 * {@link GlobalExceptionHandler} transporte le message traduit tel quel dans {@code detail}.
 */
class ErrorMessageLocalizationTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new FixtureController())
                .setControllerAdvice(new GlobalExceptionHandler())
                // Le LocaleResolver réel de l'application, pas celui par défaut de MockMvc : c'est lui
                // qui lit Accept-Language, restreint aux quatre langues gérées et retombe sur le français.
                .setLocaleResolver(new I18nConfig().localeResolver())
                .build();
    }

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("Même échec de connexion : message français avec Accept-Language: fr")
    void loginFailureIsFrenchForFrenchClients() throws Exception {
        mockMvc.perform(get("/fixture/login-failed")
                        .locale(Locale.FRENCH)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "fr"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email ou mot de passe incorrect"));
    }

    @Test
    @DisplayName("Même échec de connexion : message néerlandais avec Accept-Language: nl")
    void loginFailureIsDutchForDutchClients() throws Exception {
        mockMvc.perform(get("/fixture/login-failed")
                        .locale(Locale.of("nl"))
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "nl"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("E-mailadres of wachtwoord is onjuist"));
    }

    @Test
    @DisplayName("Le ProblemDetail transporte le message traduit sans le réécrire")
    void problemDetailCarriesTheTranslatedMessageUnchanged() throws Exception {
        mockMvc.perform(get("/fixture/login-failed")
                        .locale(Locale.GERMAN)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "de"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("E-Mail-Adresse oder Passwort ist falsch"))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("Langue non gérée sur la requête : le client reçoit le français")
    void unsupportedRequestLanguageServesFrench() throws Exception {
        mockMvc.perform(get("/fixture/login-failed")
                        .locale(Locale.ITALIAN)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "it"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email ou mot de passe incorrect"));
    }

    // --- résolution des clés, hors couche HTTP ------------------------------------------------------

    @Test
    @DisplayName("Les quatre langues résolvent le même message, chacune dans sa langue")
    void everySupportedLanguageResolves() {
        assertThat(Messages.getFor(Locale.FRENCH, "error.auth.badCredentials"))
                .isEqualTo("Email ou mot de passe incorrect");
        assertThat(Messages.getFor(Locale.ENGLISH, "error.auth.badCredentials"))
                .isEqualTo("Incorrect email or password");
        assertThat(Messages.getFor(Locale.of("nl"), "error.auth.badCredentials"))
                .isEqualTo("E-mailadres of wachtwoord is onjuist");
        assertThat(Messages.getFor(Locale.GERMAN, "error.auth.badCredentials"))
                .isEqualTo("E-Mail-Adresse oder Passwort ist falsch");
    }

    @Test
    @DisplayName("Une langue non gérée retombe sur le français, pas sur la langue du serveur")
    void unsupportedLanguageFallsBackToFrench() {
        // L'espagnol n'est pas une langue du projet : le client doit voir le français, jamais la locale
        // du système d'exploitation de la machine d'hébergement.
        assertThat(Messages.getFor(Locale.of("es"), "error.auth.badCredentials"))
                .isEqualTo("Email ou mot de passe incorrect");
        assertThat(Messages.getFor(null, "error.auth.badCredentials"))
                .isEqualTo("Email ou mot de passe incorrect");
    }

    @Test
    @DisplayName("Les messages paramétrés interpolent leurs arguments dans chaque langue")
    void parameterisedMessagesInterpolate() {
        assertThat(Messages.getFor(Locale.FRENCH, "error.order.minimumAmount", "25.00"))
                .isEqualTo("Le montant minimum de commande est de 25.00 €.");
        assertThat(Messages.getFor(Locale.ENGLISH, "error.order.minimumAmount", "25.00"))
                .isEqualTo("The minimum order amount is €25.00.");
        assertThat(Messages.getFor(Locale.of("nl"), "error.order.minQuantity", "Wassen", 6))
                .contains("Wassen")
                .contains("6");
    }

    @Test
    @DisplayName("Hors requête HTTP (tâche planifiée, test), la langue par défaut reste le français")
    void outsideAnHttpRequestTheDefaultStaysFrench() {
        LocaleContextHolder.resetLocaleContext();
        assertThat(Messages.get("error.auth.badCredentials"))
                .isEqualTo("Email ou mot de passe incorrect");
    }

    /** Rejoue le chemin « identifiants invalides » sans monter tout le contrôleur d'authentification. */
    @RestController
    static class FixtureController {

        @GetMapping("/fixture/login-failed")
        String loginFailed() {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, Messages.get("error.auth.badCredentials"));
        }
    }
}
