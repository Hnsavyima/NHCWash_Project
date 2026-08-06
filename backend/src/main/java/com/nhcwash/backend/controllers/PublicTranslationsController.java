package com.nhcwash.backend.controllers;

import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.services.AdminI18nService;
import com.nhcwash.backend.services.GlobalSettingsService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Textes personnalisés servis au site public.
 *
 * <p>Ce point de terminaison ne renvoie <b>pas</b> le catalogue de traduction : il renvoie uniquement
 * les <i>surcharges</i>, c'est-à-dire les textes qu'un administrateur a réellement modifiés. Le front
 * embarque le catalogue complet et applique ces valeurs par-dessus, clé par clé. Une réponse vide, une
 * réponse partielle ou une erreur réseau laissent donc le site parfaitement rendu : c'est le mode de
 * fonctionnement normal, pas un mode dégradé.
 */
@RestController
@RequestMapping("/api/public")
@Tag(
        name = "Textes publics",
        description = "Textes modifiés depuis l'administration, appliqués par-dessus les textes embarqués."
)
@RequiredArgsConstructor
public class PublicTranslationsController {

    private final AdminI18nService adminI18nService;
    private final GlobalSettingsService globalSettingsService;

    @GetMapping("/translations/{lang}")
    @Operation(
            summary = "Surcharges de texte d'une langue (public)",
            description = """
                    Retourne les seuls textes modifiés par un administrateur, sous forme de paires
                    clé → valeur. Les clés absentes sont rendues depuis les fichiers embarqués du front.

                    Endpoint public (sans JWT). Réponse non mise en cache : une modification est visible
                    au chargement de page suivant. Si le réglage `translationOverridesEnabled` est
                    désactivé, la réponse est un objet vide et le site revient aux textes embarqués.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Surcharges retournées (éventuellement aucune)"),
            @ApiResponse(responseCode = "400", description = "Langue non gérée")
    })
    public ResponseEntity<Map<String, String>> overrides(
            @Parameter(description = "Code langue (fr, en, nl, de).", example = "fr", required = true)
            @PathVariable(name = "lang") String lang) {
        boolean enabled = Boolean.TRUE.equals(
                globalSettingsService.getSettingsEntity().getTranslationOverridesEnabled());
        Map<String, String> body = enabled ? adminI18nService.listPublicOverrides(lang) : Map.of();
        return ResponseEntity.ok()
                // no-store : un texte corrigé doit être visible au rechargement suivant, sans attendre
                // l'expiration d'un cache navigateur ou intermédiaire.
                .cacheControl(CacheControl.noStore())
                .body(body);
    }
}
