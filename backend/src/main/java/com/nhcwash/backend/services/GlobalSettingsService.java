package com.nhcwash.backend.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nhcwash.backend.models.dtos.GlobalSettingsDto;
import com.nhcwash.backend.models.dtos.SlotGenerationSettingsDto;
import com.nhcwash.backend.models.entities.GlobalSettings;
import com.nhcwash.backend.repositories.GlobalSettingsRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GlobalSettingsService {

    private final GlobalSettingsRepository repository;

    private static final boolean DEFAULT_AUTO_GENERATION_ENABLED = true;
    private static final int DEFAULT_HORIZON_DAYS = 14;

    @Transactional
    public GlobalSettingsDto getSettingsDto() {
        return toDto(ensureRow());
    }

    @Transactional
    public GlobalSettings getSettingsEntity() {
        return ensureRow();
    }

    @Transactional(readOnly = true)
    public SlotGenerationSettingsDto getSlotGenerationSettingsDto() {
        GlobalSettings g = ensureRow();
        SlotGenerationSettingsDto dto = new SlotGenerationSettingsDto();
        dto.setAutoGenerationEnabled(g.getAutoGenerationEnabled());
        dto.setSlotGenerationHorizonDays(g.getSlotGenerationHorizonDays());
        return dto;
    }

    @Transactional
    public SlotGenerationSettingsDto updateSlotGenerationSettings(SlotGenerationSettingsDto dto) {
        GlobalSettings g = ensureRow();
        g.setAutoGenerationEnabled(dto.getAutoGenerationEnabled());
        g.setSlotGenerationHorizonDays(dto.getSlotGenerationHorizonDays());
        repository.save(g);
        return getSlotGenerationSettingsDto();
    }

    @Transactional
    public GlobalSettingsDto updateSettings(GlobalSettingsDto dto) {
        GlobalSettings g = ensureRow();
        applyDto(g, dto);
        return toDto(repository.save(g));
    }

    /**
     * Récupère la ligne singleton, la crée avec ses valeurs par défaut si absente, et rétablit
     * les valeurs par défaut des paramètres d'auto-génération si elles sont manquantes/invalides
     * (cas d'une ligne pré-existante migrée par {@code ddl-auto=update}).
     */
    private GlobalSettings ensureRow() {
        GlobalSettings g = repository.findById(GlobalSettings.SINGLETON_ID).orElseGet(this::insertDefaults);
        boolean healed = false;
        if (g.getAutoGenerationEnabled() == null) {
            g.setAutoGenerationEnabled(DEFAULT_AUTO_GENERATION_ENABLED);
            healed = true;
        }
        if (g.getSlotGenerationHorizonDays() == null || g.getSlotGenerationHorizonDays() <= 0) {
            g.setSlotGenerationHorizonDays(DEFAULT_HORIZON_DAYS);
            healed = true;
        }
        // Colonne ajoutee par ddl-auto=update sur une ligne preexistante : NULL vaut « active ».
        if (g.getTranslationOverridesEnabled() == null) {
            g.setTranslationOverridesEnabled(Boolean.TRUE);
            healed = true;
        }
        return healed ? repository.save(g) : g;
    }

    private GlobalSettings insertDefaults() {
        GlobalSettings g = defaultEntity();
        return repository.save(g);
    }

    private static GlobalSettings defaultEntity() {
        GlobalSettings g = new GlobalSettings();
        g.setId(GlobalSettings.SINGLETON_ID);
        g.setCompanyName("NHCWash");
        g.setContactEmail("hnsavyimana@gmail.com");
        g.setContactPhone("+32 465 13 41 83");
        g.setAddress("Avenue Dailly 111, 1030 Schaerbeek, Bruxelles");
        g.setVatNumber("BE 0000.000.000");
        g.setOpeningHoursDescription("Lundi – vendredi : 9h – 18h\nSamedi : 9h – 13h");
        g.setSupportEmail("hnsavyimana@gmail.com");
        g.setAutoGenerationEnabled(DEFAULT_AUTO_GENERATION_ENABLED);
        g.setSlotGenerationHorizonDays(DEFAULT_HORIZON_DAYS);
        g.setTranslationOverridesEnabled(Boolean.TRUE);
        g.setMinimumOrderAmount(new java.math.BigDecimal("25.00"));
        g.setDeliveryFee(new java.math.BigDecimal("5.00"));
        g.setFreeDeliveryThreshold(new java.math.BigDecimal("50.00"));
        return g;
    }

    private static void applyDto(GlobalSettings g, GlobalSettingsDto dto) {
        g.setCompanyName(trimToEmpty(dto.getCompanyName()));
        g.setContactEmail(trimToEmpty(dto.getContactEmail()));
        g.setContactPhone(trimToEmpty(dto.getContactPhone()));
        g.setAddress(trimToEmpty(dto.getAddress()));
        g.setVatNumber(trimToEmpty(dto.getVatNumber()));
        g.setOpeningHoursDescription(trimToEmpty(dto.getOpeningHoursDescription()));
        g.setSupportEmail(trimToEmpty(dto.getSupportEmail()));
        // Economics rules: null = rule disabled (pass through, do not coerce to zero).
        g.setMinimumOrderAmount(scale2OrNull(dto.getMinimumOrderAmount()));
        g.setDeliveryFee(scale2OrNull(dto.getDeliveryFee()));
        g.setFreeDeliveryThreshold(scale2OrNull(dto.getFreeDeliveryThreshold()));
        // Absent du corps de requete = reglage inchange, pour ne pas desactiver le levier par omission.
        if (dto.getTranslationOverridesEnabled() != null) {
            g.setTranslationOverridesEnabled(dto.getTranslationOverridesEnabled());
        }
    }

    private static String trimToEmpty(String s) {
        if (s == null) {
            return "";
        }
        return s.trim();
    }

    private static java.math.BigDecimal scale2OrNull(java.math.BigDecimal v) {
        return v == null ? null : v.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private static GlobalSettingsDto toDto(GlobalSettings g) {
        GlobalSettingsDto d = new GlobalSettingsDto();
        d.setCompanyName(g.getCompanyName());
        d.setContactEmail(g.getContactEmail());
        d.setContactPhone(g.getContactPhone());
        d.setAddress(g.getAddress());
        d.setVatNumber(g.getVatNumber());
        d.setOpeningHoursDescription(g.getOpeningHoursDescription());
        d.setSupportEmail(g.getSupportEmail());
        d.setMinimumOrderAmount(g.getMinimumOrderAmount());
        d.setDeliveryFee(g.getDeliveryFee());
        d.setFreeDeliveryThreshold(g.getFreeDeliveryThreshold());
        d.setTranslationOverridesEnabled(g.getTranslationOverridesEnabled());
        return d;
    }
}
