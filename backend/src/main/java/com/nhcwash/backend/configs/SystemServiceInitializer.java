package com.nhcwash.backend.configs;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nhcwash.backend.models.entities.GlobalSettings;
import com.nhcwash.backend.models.entities.Service;
import com.nhcwash.backend.models.entities.ServiceCategory;
import com.nhcwash.backend.models.enumerations.PricingUnit;
import com.nhcwash.backend.repositories.ServiceCategoryRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.services.GlobalSettingsService;
import com.nhcwash.backend.util.TurnaroundCalculator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Runs under <b>all</b> profiles (unlike {@code @Profile("dev")} {@link DevDataSeeder}) and, after it:
 * <ol>
 *   <li>ensures the internal {@code DELIVERY_FEE} system service exists (the fee line depends on it);</li>
 *   <li><b>backfills</b> EN/NL/DE catalogue translations onto existing services/categories whose
 *       translation columns are still null/empty — so DBs created before the translation columns get
 *       translated without a reset. Idempotent: never overwrites a non-empty translation (admin edits win).</li>
 * </ol>
 */
@Component
@Order(10)
@RequiredArgsConstructor
@Slf4j
public class SystemServiceInitializer implements CommandLineRunner {

    public static final String DELIVERY_FEE_CODE = "DELIVERY_FEE";
    private static final BigDecimal FALLBACK_DELIVERY_FEE = new BigDecimal("5.00");

    private final ServiceRepository serviceRepository;
    private final ServiceCategoryRepository serviceCategoryRepository;
    private final GlobalSettingsService globalSettingsService;

    private static final String EXPRESS_NAME = "Option Express 24h";
    private static final String OPTIONS_CATEGORY = "Options";

    @Override
    @Transactional
    public void run(String... args) {
        serviceRepository.findBySystemCode(DELIVERY_FEE_CODE).orElseGet(this::createDeliveryFeeService);
        ensureExpressService();
        backfillTranslations();
    }

    /**
     * Ensures the public "Option Express 24h" catalogue service (24h turnaround) exists in every
     * environment, in an "Options" category, carrying the stable {@code EXPRESS_24H} systemCode used to
     * identify it for scheduling. It stays a normal, orderable, editable product (see
     * {@code Service.isHiddenSystemService}). Idempotent: keyed by systemCode; if a legacy Express row
     * (created before this identifier) exists it is migrated in place — only the systemCode is set, never
     * the name/price/translations. Runs in all profiles, no reset.
     */
    private void ensureExpressService() {
        // Already carries the identifier → nothing to do.
        if (serviceRepository.findBySystemCode(TurnaroundCalculator.EXPRESS_SYSTEM_CODE).isPresent()) {
            return;
        }
        // Legacy Express row (systemCode not yet set): migrate in place, touching only the systemCode.
        Service legacy = serviceRepository.findAll().stream()
                .filter(s -> s.getSystemCode() == null && EXPRESS_NAME.equalsIgnoreCase(s.getName()))
                .findFirst()
                .orElse(null);
        if (legacy != null) {
            legacy.setSystemCode(TurnaroundCalculator.EXPRESS_SYSTEM_CODE);
            serviceRepository.save(legacy);
            log.info("Migrated existing '{}' service: systemCode set to {}", EXPRESS_NAME, TurnaroundCalculator.EXPRESS_SYSTEM_CODE);
            return;
        }
        ServiceCategory options = serviceCategoryRepository.findAll().stream()
                .filter(c -> OPTIONS_CATEGORY.equalsIgnoreCase(c.getName()))
                .findFirst()
                .orElseGet(() -> {
                    ServiceCategory c = new ServiceCategory();
                    c.setName(OPTIONS_CATEGORY);
                    c.setNameTranslations(CatalogTranslations.categoryByFrenchName(OPTIONS_CATEGORY));
                    return serviceCategoryRepository.save(c);
                });

        Service s = new Service();
        s.setName(EXPRESS_NAME);
        s.setDescription("Traitement prioritaire : livraison possible 24h après la collecte.");
        CatalogTranslations.ServiceTr tr = CatalogTranslations.serviceByFrenchName(EXPRESS_NAME);
        if (tr != null) {
            s.setNameTranslations(tr.name());
            s.setDescriptionTranslations(tr.description());
        }
        s.setPricingUnit(PricingUnit.FLAT);
        s.setBasePrice(new BigDecimal("5.00"));
        s.setEstimatedDelayHours(24);
        s.setSystemCode(TurnaroundCalculator.EXPRESS_SYSTEM_CODE);
        s.setCategory(options);
        s.setIsActive(true);
        Service saved = serviceRepository.save(s);
        log.info("Catalogue service '{}' created (id={}, category={})", EXPRESS_NAME, saved.getServiceId(), OPTIONS_CATEGORY);
    }

    /** Populates missing EN/NL/DE translations on known seeded services and categories (idempotent). */
    private void backfillTranslations() {
        int servicesUpdated = 0;
        for (Service s : serviceRepository.findAll()) {
            CatalogTranslations.ServiceTr tr = CatalogTranslations.serviceByFrenchName(s.getName());
            if (tr == null) {
                continue;
            }
            boolean changed = false;
            if (isEmpty(s.getNameTranslations()) && tr.name() != null) {
                s.setNameTranslations(tr.name());
                changed = true;
            }
            if (isEmpty(s.getDescriptionTranslations()) && tr.description() != null) {
                s.setDescriptionTranslations(tr.description());
                changed = true;
            }
            if (changed) {
                serviceRepository.save(s);
                servicesUpdated++;
            }
        }

        int categoriesUpdated = 0;
        for (ServiceCategory c : serviceCategoryRepository.findAll()) {
            Map<String, String> nameTr = CatalogTranslations.categoryByFrenchName(c.getName());
            if (nameTr != null && isEmpty(c.getNameTranslations())) {
                c.setNameTranslations(nameTr);
                serviceCategoryRepository.save(c);
                categoriesUpdated++;
            }
        }

        if (servicesUpdated > 0 || categoriesUpdated > 0) {
            log.info("Catalogue translation backfill: {} services, {} categories updated", servicesUpdated, categoriesUpdated);
        }
    }

    private static boolean isEmpty(Map<String, String> m) {
        return m == null || m.isEmpty();
    }

    private Service createDeliveryFeeService() {
        BigDecimal basePrice = FALLBACK_DELIVERY_FEE;
        try {
            GlobalSettings settings = globalSettingsService.getSettingsEntity();
            if (settings.getDeliveryFee() != null) {
                basePrice = settings.getDeliveryFee();
            }
        } catch (RuntimeException e) {
            log.warn("Could not read delivery fee from settings, using fallback {}: {}", FALLBACK_DELIVERY_FEE, e.getMessage());
        }

        Service s = new Service();
        s.setSystemCode(DELIVERY_FEE_CODE);
        s.setName("Frais de livraison");
        s.setDescription("Frais de livraison appliqués automatiquement à la commande.");
        CatalogTranslations.ServiceTr tr = CatalogTranslations.serviceByFrenchName("Frais de livraison");
        if (tr != null) {
            s.setNameTranslations(tr.name());
            s.setDescriptionTranslations(tr.description());
        }
        s.setPricingUnit(PricingUnit.FLAT);
        s.setBasePrice(basePrice);
        s.setEstimatedDelayHours(null);
        s.setCategory(null);
        s.setIsActive(false); // never listed in the public catalogue
        Service saved = serviceRepository.save(s);
        log.info("System service '{}' created (id={}, basePrice={})", DELIVERY_FEE_CODE, saved.getServiceId(), basePrice);
        return saved;
    }
}
