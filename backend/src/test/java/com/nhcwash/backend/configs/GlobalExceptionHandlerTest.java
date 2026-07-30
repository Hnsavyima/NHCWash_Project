package com.nhcwash.backend.configs;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Les trois familles d'erreur de l'API doivent désormais produire <b>un seul et même corps</b>
 * ({@link org.springframework.http.ProblemDetail}, RFC 7807) : erreur métier levée par un service,
 * échec de validation Bean, et exception inattendue.
 *
 * <p>Montage volontairement autonome ({@code standaloneSetup}) plutôt que {@code @WebMvcTest} : le projet
 * ne charge aucun contexte Spring dans ses tests, et un slice MVC tirerait {@code WebSecurityConfig} et
 * {@code JwtUtils} — donc la propriété {@code nhcwash.app.jwt-secret} — ce qui rendrait le test fragile en
 * intégration continue. Ici, seuls le contrôleur-fixture et l'advice sont montés.
 *
 * <p>Limite assumée : le cas « route inconnue » n'est pas vérifiable en montage autonome (aucun
 * DispatcherServlet complet). Il est couvert par la vérification manuelle sur l'application démarrée.
 */
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new FixtureController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("Erreur métier (ResponseStatusException) : statut et raison conservés dans detail")
    void businessErrorKeepsStatusAndReason() throws Exception {
        mockMvc.perform(get("/fixture/business-error"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("Commande introuvable"))
                .andExpect(jsonPath("$.instance").value("/fixture/business-error"));
    }

    @Test
    @DisplayName("ResponseStatusException sans raison : detail retombe sur le libellé du statut")
    void businessErrorWithoutReasonStillHasDetail() throws Exception {
        mockMvc.perform(get("/fixture/business-error-no-reason"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("Conflict"));
    }

    @Test
    @DisplayName("Validation Bean : même enveloppe, detail exploitable + errors[] détaillé")
    void validationErrorUsesTheSameEnvelope() throws Exception {
        mockMvc.perform(post("/fixture/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"pas-un-email\",\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                // Le générique « Invalid request content. » de Spring est remplacé par un message utile,
                // c'est lui que lib/api.ts affichera (il lit "detail" en premier).
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not("Invalid request content.")))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors[0].field").exists())
                .andExpect(jsonPath("$.errors[0].defaultMessage").exists());
    }

    @Test
    @DisplayName("Exception inattendue : 500 générique, sans stack trace ni message technique dans le corps")
    void unexpectedExceptionIsGenericAndLeaksNothing() throws Exception {
        mockMvc.perform(get("/fixture/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.detail").value("Une erreur interne est survenue."))
                // Le message d'origine ne doit jamais transparaître côté client.
                .andExpect(jsonPath("$.detail")
                        .value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret-interne"))))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.stackTrace").doesNotExist());
    }

    @Test
    @DisplayName("Refus @PreAuthorize : 403 et non 500 (le filet Exception ne doit pas l'avaler)")
    void authorizationDenialStaysA403() throws Exception {
        mockMvc.perform(get("/fixture/denied"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Accès refusé."));
    }

    @Test
    @DisplayName("Les trois familles partagent exactement les mêmes clés d'enveloppe")
    void allThreeShapesShareTheSameKeys() throws Exception {
        // C'est l'assertion centrale de la tâche : une seule forme d'erreur pour toute l'API.
        // Note : "type" n'est pas attendu — sa valeur par défaut RFC 7807 (about:blank) est omise par
        // Spring à la sérialisation, sur tous les chemins. L'enveloppe commune est donc
        // title / status / detail / instance.
        for (var call : java.util.List.of(
                get("/fixture/business-error"),
                get("/fixture/boom"),
                get("/fixture/denied"))) {
            mockMvc.perform(call)
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.title").exists())
                    .andExpect(jsonPath("$.status").exists())
                    .andExpect(jsonPath("$.detail").exists())
                    .andExpect(jsonPath("$.instance").exists());
        }

        mockMvc.perform(post("/fixture/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"pas-un-email\",\"name\":\"\"}"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").exists())
                .andExpect(jsonPath("$.status").exists())
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.instance").exists());
    }

    /** Contrôleur-fixture : une route par famille d'erreur. Jamais exposé hors de ce test. */
    @RestController
    static class FixtureController {

        @GetMapping("/fixture/business-error")
        String businessError() {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable");
        }

        @GetMapping("/fixture/business-error-no-reason")
        String businessErrorNoReason() {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }

        @PostMapping("/fixture/validate")
        String validate(@Valid @RequestBody FixturePayload payload) {
            return "ok";
        }

        @GetMapping("/fixture/boom")
        String boom() {
            throw new IllegalStateException("détail-secret-interne à ne pas exposer");
        }

        @GetMapping("/fixture/denied")
        String denied() {
            throw new AuthorizationDeniedException("Access Denied");
        }
    }

    /** Charge utile minimale portant deux contraintes de validation. */
    static class FixturePayload {

        @Email(message = "Email invalide")
        @NotBlank(message = "L'email est obligatoire")
        private String email;

        @NotBlank(message = "Le nom est obligatoire")
        private String name;

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }
}
