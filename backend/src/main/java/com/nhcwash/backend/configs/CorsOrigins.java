package com.nhcwash.backend.configs;

import java.util.Arrays;
import java.util.List;

/**
 * Lecture unique de la liste d'origines CORS autorisées.
 *
 * <p>Le projet configure CORS à <b>deux</b> endroits : {@link WebSecurityConfig#corsConfigurationSource()}
 * (utilisé par la chaîne de filtres Spring Security) et {@link CorsConfig} (le {@code WebMvcConfigurer}).
 * Les deux doivent lire la même propriété, sinon elles divergent silencieusement et l'on finit par
 * déboguer un refus CORS fantôme. Cette classe est le seul point d'analyse de la valeur.
 *
 * <p>La propriété {@code app.cors.allowed-origins} est une liste séparée par des virgules, surchargeable
 * par la variable d'environnement {@code APP_CORS_ORIGINS} (voir {@code application.properties}). Sa
 * valeur par défaut reproduit exactement les quatre origines de développement codées en dur auparavant :
 * aucun fichier {@code .env} n'est donc nécessaire en local.
 *
 * <p>La liste n'est jamais un joker : {@code allowCredentials(true)} est actif, et la combinaison
 * « {@code *} + credentials » est refusée par la spécification CORS comme par Spring.
 */
final class CorsOrigins {

    /** Valeur par défaut, identique au comportement historique codé en dur. */
    static final String DEFAULT = "http://localhost:5173,http://127.0.0.1:5173,"
            + "http://localhost:5174,http://127.0.0.1:5174";

    private CorsOrigins() {
        // classe utilitaire statique
    }

    /** Découpe sur les virgules, retire les espaces, ignore les entrées vides. */
    static List<String> parse(String commaSeparated) {
        if (commaSeparated == null || commaSeparated.isBlank()) {
            return parse(DEFAULT);
        }
        return Arrays.stream(commaSeparated.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
    }
}
