package com.nhcwash.backend.controllers;

import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.services.LinkedDataService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Linked-data (Web 3.0) projection of the public catalogue and review wall, served as
 * {@code application/ld+json} so it is machine-readable without executing the SPA's JavaScript.
 *
 * <p>Read-only and unauthenticated: it re-serialises data already public through
 * {@code /api/services} and {@code /api/reviews} using schema.org vocabulary.
 */
@RestController
@RequestMapping("/api/linked-data")
@Tag(
        name = "Données liées (JSON-LD)",
        description = "Projection schema.org du catalogue public et des avis publiés (Web sémantique)."
)
@RequiredArgsConstructor
public class LinkedDataController {

    static final String LD_JSON = "application/ld+json";
    /**
     * The catalogue only changes when an administrator edits it: an hour of shared caching spares the
     * database without letting a price go stale for long. Crawlers and aggregators are the intended
     * consumers here, so caching — not rate limiting — is the right pressure valve.
     */
    private static final long SERVICES_MAX_AGE_SECONDS = 3600L;
    /** Reviews arrive continuously; a quarter of an hour keeps the wall fresh while still absorbing polling. */
    private static final long REVIEWS_MAX_AGE_SECONDS = 900L;

    private final LinkedDataService linkedDataService;

    @GetMapping(value = "/services", produces = LD_JSON)
    @Operation(
            summary = "Catalogue des services en JSON-LD (public)",
            description = """
                    Retourne le catalogue public actif sous forme de document schema.org
                    (ItemList de Service, chacun avec une Offer et une UnitPriceSpecification
                    distinguant le tarif au kilogramme du tarif à la pièce).

                    Endpoint public (sans JWT), en lecture seule. Le paramètre 'lang' suit la même
                    résolution de traduction que GET /api/services.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Document JSON-LD du catalogue")
    })
    public ResponseEntity<Map<String, Object>> services(
            @Parameter(description = "Code de langue des libellés retournés (si une traduction existe).", example = "fr")
            @RequestParam(name = "lang", defaultValue = "fr") String lang
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(SERVICES_MAX_AGE_SECONDS, TimeUnit.SECONDS).cachePublic())
                .body(linkedDataService.servicesDocument(lang));
    }

    @GetMapping(value = "/reviews", produces = LD_JSON)
    @Operation(
            summary = "Avis clients en JSON-LD (public)",
            description = """
                    Retourne le nœud schema.org de l'entreprise portant son AggregateRating et les
                    avis publiés les plus récents (Review). Aucune donnée personnelle supplémentaire
                    par rapport à GET /api/reviews : seul le nom d'affichage abrégé est exposé.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Document JSON-LD des avis publiés")
    })
    public ResponseEntity<Map<String, Object>> reviews() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(REVIEWS_MAX_AGE_SECONDS, TimeUnit.SECONDS).cachePublic())
                .body(linkedDataService.reviewsDocument());
    }
}
