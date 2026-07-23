package com.nhcwash.backend.util;

import java.util.Map;

/**
 * Resolves DB-backed content translations. French lives in the base field (source language); other
 * languages live in a {@code {"en":..,"nl":..,"de":..}} JSON map. Resolution never returns blank or a
 * key: it falls back to the French base whenever the requested translation is absent or empty.
 */
public final class TranslationResolver {

    private TranslationResolver() {
    }

    /** Requested language → translation if present and non-blank, else the French base. */
    public static String resolve(String base, Map<String, String> translations, String lang) {
        if (translations != null && lang != null) {
            String v = translations.get(normalizeLang(lang));
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return base;
    }

    /** Normalizes an incoming locale (e.g. {@code fr-BE}, {@code EN}) to a 2-letter lowercase code; defaults to {@code fr}. */
    public static String normalizeLang(String lang) {
        if (lang == null) {
            return "fr";
        }
        String l = lang.trim().toLowerCase();
        if (l.length() > 2) {
            l = l.substring(0, 2);
        }
        return l.isEmpty() ? "fr" : l;
    }
}
