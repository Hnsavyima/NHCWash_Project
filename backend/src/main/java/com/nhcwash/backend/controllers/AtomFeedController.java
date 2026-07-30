package com.nhcwash.backend.controllers;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.services.AtomFeedService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Atom 1.0 syndication of the published customer reviews — the machine-readable, subscribable view
 * of the review wall, readable without executing the SPA's JavaScript.
 */
@RestController
@Tag(
        name = "Flux de syndication (Atom)",
        description = "Flux Atom 1.0 des avis clients publiés (Web sémantique)."
)
@RequiredArgsConstructor
public class AtomFeedController {

    static final String ATOM_XML = "application/atom+xml";
    /** Aligned with GET /api/linked-data/reviews: reviews arrive continuously, 15 min absorbs polling. */
    private static final long MAX_AGE_SECONDS = 900L;

    private final AtomFeedService atomFeedService;

    @GetMapping(value = "/feed.atom", produces = ATOM_XML + ";charset=UTF-8")
    @Operation(
            summary = "Flux Atom des avis publiés (public)",
            description = """
                    Retourne les avis clients publiés, du plus récent au plus ancien, sous forme de
                    document Atom 1.0 souscriptible par un agrégateur.

                    Renvoie 503 tant que l'origine publique du site (NHCWASH_SITE_BASE_URL) n'est pas
                    configurée : atom:id est obligatoire sur le flux ET sur chaque entrée, et les
                    lecteurs de flux stockent ces identifiants durablement. Publier une identité
                    provisoire polluerait irréversiblement chaque abonné.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Flux Atom des avis publiés"),
            @ApiResponse(responseCode = "503", description = "Origine publique du site non configurée")
    })
    public ResponseEntity<String> feed() {
        if (!atomFeedService.isPublishable()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .body("""
                            Flux Atom indisponible : l'origine publique du site n'est pas configurée.
                            Renseignez NHCWASH_SITE_BASE_URL (propriete nhcwash.site.base-url) puis reessayez.
                            """);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(ATOM_XML + ";charset=UTF-8"))
                .cacheControl(CacheControl.maxAge(MAX_AGE_SECONDS, TimeUnit.SECONDS).cachePublic())
                .body(atomFeedService.render());
    }
}
