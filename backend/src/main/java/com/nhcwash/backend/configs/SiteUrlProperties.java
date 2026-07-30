package com.nhcwash.backend.configs;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Public origin of the site ({@code nhcwash.site.base-url}, fed by {@code NHCWASH_SITE_BASE_URL}),
 * used to mint stable identifiers in the machine-readable documents (JSON-LD {@code @id}/{@code url}).
 *
 * <p><b>Deliberately has no development default.</b> When the property is absent or blank this class
 * yields {@link Optional#empty()} and every caller must then OMIT the identifier rather than emit a
 * {@code localhost} URL: a missing identifier is valid linked data, whereas a wrong one pollutes every
 * consumer that dereferences it (and, once published, is cached far beyond our control).
 */
@Component
public class SiteUrlProperties {

    /** Configured origin, already trimmed and stripped of trailing slashes; {@code null} when unset. */
    private final String baseUrl;

    public SiteUrlProperties(@Value("${nhcwash.site.base-url:}") String baseUrl) {
        this.baseUrl = normalize(baseUrl);
    }

    /** True when a usable public origin has been configured. */
    public boolean isConfigured() {
        return baseUrl != null;
    }

    /** The configured origin without a trailing slash, or empty when unset/blank. */
    public Optional<String> baseUrl() {
        return Optional.ofNullable(baseUrl);
    }

    /**
     * Absolute URL for a site-relative path, or empty when no origin is configured.
     * A null/blank/"/" path maps to the site root.
     */
    public Optional<String> absolute(String path) {
        if (baseUrl == null) {
            return Optional.empty();
        }
        if (path == null || path.isBlank() || "/".equals(path)) {
            return Optional.of(baseUrl + "/");
        }
        return Optional.of(baseUrl + (path.startsWith("/") ? path : "/" + path));
    }

    /** Trims, drops trailing slashes, and maps anything empty to {@code null} (= not configured). */
    private static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed.isEmpty() ? null : trimmed;
    }
}
