package com.nhcwash.backend.services;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nhcwash.backend.models.dtos.LanguageAdminDto;
import com.nhcwash.backend.models.dtos.PublicSiteLanguageDto;
import com.nhcwash.backend.models.dtos.TranslationBulkPutDto;
import com.nhcwash.backend.models.dtos.TranslationEntryDto;
import com.nhcwash.backend.models.entities.SiteLanguage;
import com.nhcwash.backend.models.entities.SiteTranslation;
import com.nhcwash.backend.repositories.SiteLanguageRepository;
import com.nhcwash.backend.repositories.SiteTranslationRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AdminI18nService {

    private static final Set<String> ALLOWED_LANG = Set.of("fr", "en", "nl", "de");

    private final SiteLanguageRepository siteLanguageRepository;
    private final SiteTranslationRepository siteTranslationRepository;
    private final SiteLanguageDefaultProvider siteLanguageDefaultProvider;
    private final ObjectMapper objectMapper;

    public List<LanguageAdminDto> listLanguages() {
        return siteLanguageRepository.findAllByOrderBySortOrderAsc().stream().map(this::toLangDto).toList();
    }

    /**
     * Langues actives pour l'interface publique, avec l'indicateur de langue par défaut.
     *
     * <p>{@code defaultLanguage} est exposé ici parce que le front en a besoin <b>avant</b> toute
     * authentification : c'est lui qui détermine la langue d'accueil d'un visiteur qui n'a encore rien
     * choisi. Sans lui, le réglage de l'admin restait purement décoratif.
     */
    public List<PublicSiteLanguageDto> listPublicActiveLanguages() {
        return siteLanguageRepository.findAllByActiveTrueOrderBySortOrderAsc().stream()
                .map(l -> new PublicSiteLanguageDto(l.getCode(), l.getNativeLabel(), l.isDefaultLanguage()))
                .toList();
    }

    @Transactional
    public LanguageAdminDto toggleLanguage(String rawCode) {
        String code = normalizeCode(rawCode);
        SiteLanguage lang = siteLanguageRepository.findById(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown language: " + code));
        if (lang.isActive()) {
            if (siteLanguageRepository.countByActiveTrue() <= 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one language must remain active");
            }
            if (lang.isDefaultLanguage()) {
                lang.setDefaultLanguage(false);
                SiteLanguage nextDefault = siteLanguageRepository.findAllByOrderBySortOrderAsc().stream()
                        .filter(l -> !l.getCode().equals(code) && l.isActive())
                        .findFirst()
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "No successor for default"));
                nextDefault.setDefaultLanguage(true);
                siteLanguageRepository.save(nextDefault);
            }
            lang.setActive(false);
        } else {
            lang.setActive(true);
        }
        LanguageAdminDto saved = toLangDto(siteLanguageRepository.save(lang));
        // Désactiver la langue par défaut transfère le défaut à sa suivante : le cache serveur doit suivre.
        siteLanguageDefaultProvider.refresh();
        return saved;
    }

    @Transactional
    public List<LanguageAdminDto> setDefaultLanguage(String rawCode) {
        String code = normalizeCode(rawCode);
        if (!siteLanguageRepository.existsById(code)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown language: " + code);
        }
        List<SiteLanguage> all = siteLanguageRepository.findAllByOrderBySortOrderAsc();
        for (SiteLanguage l : all) {
            boolean isTarget = l.getCode().equals(code);
            l.setDefaultLanguage(isTarget);
            if (isTarget) {
                l.setActive(true);
            }
        }
        siteLanguageRepository.saveAll(all);
        // Republie immédiatement : e-mails, factures et messages d'erreur suivent la nouvelle langue sans
        // redémarrage. La requête de relecture vide d'abord le contexte de persistance (flush automatique),
        // elle voit donc bien les lignes qui viennent d'être écrites.
        siteLanguageDefaultProvider.refresh();
        return listLanguages();
    }

    public List<TranslationEntryDto> getTranslations(String rawLang) {
        String lang = normalizeCode(rawLang);
        assertAllowed(lang);
        return siteTranslationRepository.findByLangCodeOrderByMsgKeyAsc(lang).stream()
                .map(t -> new TranslationEntryDto(t.getMsgKey(), t.getMsgValue()))
                .toList();
    }

    @Transactional
    public void putTranslations(TranslationBulkPutDto dto) {
        String lang = normalizeCode(dto.getLangCode());
        assertAllowed(lang);
        if (dto.getValues() == null || dto.getValues().isEmpty()) {
            return;
        }
        for (Map.Entry<String, String> e : dto.getValues().entrySet()) {
            String key = e.getKey();
            if (key == null || key.isBlank()) {
                continue;
            }
            if (key.length() > 500) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Key too long: " + key.substring(0, 40) + "…");
            }
            String val = e.getValue() != null ? e.getValue() : "";
            SiteTranslation existing = siteTranslationRepository.findByLangCodeAndMsgKey(lang, key).orElse(null);
            // Le formulaire renvoie l'intégralité du catalogue à chaque enregistrement, pas seulement les
            // champs touchés. Estampiller toutes les lignes reçues marquerait donc 604 textes comme
            // « modifiés par l'administrateur » dès la première sauvegarde, et publierait d'un coup les
            // valeurs anciennes de la table. On ne date que les lignes dont la valeur change réellement.
            if (existing != null && val.equals(existing.getMsgValue())) {
                continue;
            }
            SiteTranslation row = existing;
            if (row == null) {
                row = new SiteTranslation();
                row.setLangCode(lang);
                row.setMsgKey(key);
            }
            row.setMsgValue(val);
            row.setEditedAt(LocalDateTime.now());
            siteTranslationRepository.save(row);
        }
    }

    /**
     * Surcharges de traduction servies au site public : uniquement les lignes qu'un administrateur a
     * réellement modifiées. Une clé sans ligne — plus de la moitié du catalogue — n'apparaît pas ici et
     * reste rendue depuis les fichiers embarqués du front.
     */
    @Transactional(readOnly = true)
    public Map<String, String> listPublicOverrides(String rawLang) {
        String lang = normalizeCode(rawLang);
        assertAllowed(lang);
        Map<String, String> out = new LinkedHashMap<>();
        for (SiteTranslation t : siteTranslationRepository.findByLangCodeAndEditedAtIsNotNullOrderByMsgKeyAsc(lang)) {
            String value = t.getMsgValue();
            // Une valeur vide effacerait un libellé côté visiteur : elle est écartée ici en plus de l'être
            // au moment de la fusion côté front. Deux barrières, car le coût d'un libellé vide est élevé.
            if (value != null && !value.isBlank()) {
                out.put(t.getMsgKey(), value);
            }
        }
        return out;
    }

    public static void flattenJson(String prefix, JsonNode node, Map<String, String> out) {
        if (node == null || node.isNull()) {
            return;
        }
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> {
                String p = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
                flattenJson(p, entry.getValue(), out);
            });
        } else if (node.isArray()) {
            int i = 0;
            for (JsonNode item : node) {
                flattenJson(prefix + "[" + i + "]", item, out);
                i++;
            }
        } else {
            out.put(prefix, node.asText(""));
        }
    }

    public Map<String, String> readSeedFlat(String lang) throws java.io.IOException {
        var resource = new org.springframework.core.io.ClassPathResource("i18n-seed/" + lang + ".json");
        if (!resource.exists()) {
            return Map.of();
        }
        JsonNode root = objectMapper.readTree(resource.getInputStream());
        Map<String, String> flat = new LinkedHashMap<>();
        flattenJson("", root, flat);
        return flat;
    }

    @Transactional
    public void seedFromClasspathIfEmpty() throws java.io.IOException {
        if (siteLanguageRepository.count() == 0) {
            List<SiteLanguage> langs = new ArrayList<>();
            langs.add(langRow("fr", "Français", "Français", "🇫🇷", true, true, 0));
            langs.add(langRow("en", "English", "English", "🇬🇧", true, false, 1));
            langs.add(langRow("nl", "Nederlands", "Nederlands", "🇳🇱", true, false, 2));
            langs.add(langRow("de", "German", "Deutsch", "🇩🇪", true, false, 3));
            siteLanguageRepository.saveAll(langs);
        }
        if (siteTranslationRepository.count() == 0) {
            for (String lang : ALLOWED_LANG) {
                seedTranslationsForLang(lang);
            }
        }
    }

    /**
     * Adds {@code de} (and empty translation sets) for databases created before German was supported.
     */
    @Transactional
    public void ensureSupportedLanguagesAndMissingTranslations() throws IOException {
        if (!siteLanguageRepository.existsById("de")) {
            siteLanguageRepository.save(langRow("de", "German", "Deutsch", "🇩🇪", true, false, 3));
        }
        for (String lang : ALLOWED_LANG) {
            if (siteTranslationRepository.countByLangCode(lang) == 0) {
                seedTranslationsForLang(lang);
            }
        }
    }

    private void seedTranslationsForLang(String lang) throws IOException {
        Map<String, String> flat = readSeedFlat(lang);
        if (flat.isEmpty()) {
            return;
        }
        List<SiteTranslation> batch = new ArrayList<>();
        for (Map.Entry<String, String> e : flat.entrySet()) {
            SiteTranslation t = new SiteTranslation();
            t.setLangCode(lang);
            t.setMsgKey(e.getKey());
            t.setMsgValue(e.getValue());
            batch.add(t);
            if (batch.size() >= 400) {
                siteTranslationRepository.saveAll(batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            siteTranslationRepository.saveAll(batch);
        }
    }

    private static SiteLanguage langRow(String code, String display, String nativeLbl, String flag, boolean active,
            boolean def, int sort) {
        SiteLanguage l = new SiteLanguage();
        l.setCode(code);
        l.setDisplayName(display);
        l.setNativeLabel(nativeLbl);
        l.setFlagEmoji(flag);
        l.setActive(active);
        l.setDefaultLanguage(def);
        l.setSortOrder(sort);
        return l;
    }

    private LanguageAdminDto toLangDto(SiteLanguage l) {
        return new LanguageAdminDto(l.getCode(), l.getDisplayName(), l.getNativeLabel(), l.getFlagEmoji(), l.isActive(),
                l.isDefaultLanguage());
    }

    private static String normalizeCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lang code required");
        }
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    private static void assertAllowed(String code) {
        if (!ALLOWED_LANG.contains(code)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported language: " + code);
        }
    }
}
