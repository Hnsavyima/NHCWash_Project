package com.nhcwash.backend.services;

import java.math.RoundingMode;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.ServiceUpsertRequest;
import com.nhcwash.backend.models.entities.ServiceCategory;
import com.nhcwash.backend.models.enumerations.PricingUnit;
import com.nhcwash.backend.repositories.ServiceCategoryRepository;
import com.nhcwash.backend.repositories.ServiceRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AdminCatalogService {

    private final ServiceRepository serviceRepository;
    private final ServiceCategoryRepository serviceCategoryRepository;

    @Transactional
    public com.nhcwash.backend.models.entities.Service setServiceActive(Long serviceId, boolean active) {
        com.nhcwash.backend.models.entities.Service s = serviceRepository.findById(serviceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Service introuvable"));
        rejectSystemService(s);
        s.setIsActive(active);
        return serviceRepository.save(s);
    }

    @Transactional
    public com.nhcwash.backend.models.entities.Service createService(ServiceUpsertRequest req) {
        ServiceCategory category = serviceCategoryRepository.findById(req.getCategoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Catégorie introuvable"));
        com.nhcwash.backend.models.entities.Service s = new com.nhcwash.backend.models.entities.Service();
        applyUpsert(s, category, req);
        return serviceRepository.save(s);
    }

    @Transactional
    public com.nhcwash.backend.models.entities.Service updateService(Long serviceId, ServiceUpsertRequest req) {
        com.nhcwash.backend.models.entities.Service s = serviceRepository.findById(serviceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Service introuvable"));
        rejectSystemService(s);
        ServiceCategory category = serviceCategoryRepository.findById(req.getCategoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Catégorie introuvable"));
        applyUpsert(s, category, req);
        return serviceRepository.save(s);
    }

    private void applyUpsert(com.nhcwash.backend.models.entities.Service s, ServiceCategory category, ServiceUpsertRequest req) {
        if (req.getBasePrice().signum() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le prix ne peut pas être négatif");
        }
        s.setCategory(category);
        s.setName(req.getName().trim());
        String desc = req.getDescription();
        s.setDescription(desc != null && !desc.isBlank() ? desc.trim() : null);
        s.setBasePrice(req.getBasePrice().setScale(2, RoundingMode.HALF_UP));
        Integer delay = req.getEstimatedDelayHours();
        s.setEstimatedDelayHours(delay != null ? delay : 24);
        Boolean active = req.getActive();
        s.setIsActive(active != null ? active : Boolean.TRUE);
        // pricingUnit is @NotNull on the request, but default defensively (seeders/imports reuse this path indirectly).
        s.setPricingUnit(req.getPricingUnit() != null ? req.getPricingUnit() : PricingUnit.PER_ITEM);
        s.setMinQuantity(req.getMinQuantity());
        s.setNameTranslations(cleanTranslations(req.getNameTranslations()));
        s.setDescriptionTranslations(cleanTranslations(req.getDescriptionTranslations()));
        // systemCode is intentionally never set from the admin API.
    }

    /** Drops blank/null entries; returns null when nothing remains (French-only save). */
    private static java.util.Map<String, String> cleanTranslations(java.util.Map<String, String> in) {
        if (in == null || in.isEmpty()) {
            return null;
        }
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        in.forEach((k, v) -> {
            if (k != null && v != null && !v.isBlank()) {
                out.put(k.trim().toLowerCase(), v.trim());
            }
        });
        return out.isEmpty() ? null : out;
    }

    /** Hidden system services (e.g. DELIVERY_FEE) are managed internally, never via the catalogue admin API.
     *  Express carries a systemCode but is a normal editable product, so it is NOT rejected. */
    private static void rejectSystemService(com.nhcwash.backend.models.entities.Service s) {
        if (s.isHiddenSystemService()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Ce service système ne peut pas être modifié via le catalogue.");
        }
    }
}
