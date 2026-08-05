package com.nhcwash.backend.services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nhcwash.backend.configs.SiteUrlProperties;
import com.nhcwash.backend.models.dtos.ReviewPublicDTO;
import com.nhcwash.backend.models.dtos.ReviewSummaryDTO;
import com.nhcwash.backend.models.dtos.ReviewWallDTO;
import com.nhcwash.backend.models.dtos.ServiceDTO;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.enumerations.PricingUnit;
import com.nhcwash.backend.repositories.ServiceRepository;

import lombok.RequiredArgsConstructor;

/**
 * Builds the schema.org JSON-LD documents served by {@code /api/linked-data/**}.
 *
 * <p>Read-only projection of data that is <b>already public</b> through {@code /api/services} and
 * {@code /api/reviews}: it adds vocabulary, never data. Localisation is delegated to
 * {@link DtoConverter#toServiceDto} (hence {@code TranslationResolver}) and the published-review
 * selection to {@link ReviewService#listPublished}, so this class holds no duplicate business rule.
 */
@Service
@RequiredArgsConstructor
public class LinkedDataService {

    private static final String CONTEXT = "https://schema.org";
    /** schema.org subtype of LocalBusiness matching the homepage node. */
    private static final String BUSINESS_TYPE = "DryCleaningOrLaundry";
    private static final String CURRENCY = "EUR";
    private static final int BEST_RATING = 5;
    private static final int WORST_RATING = 1;
    /** Mirrors ReviewService.MAX_PAGE_SIZE — the public wall never exposes more than one page. */
    static final int MAX_REVIEWS = 50;

    /**
     * UN/CEFACT Common Codes: the closed, machine-readable vocabulary schema.org expects in
     * {@code unitCode}. KGM = kilogram, C62 = "one" (piece/item). A FLAT (lump-sum) price has no
     * per-unit dimension, so it deliberately carries no unitCode.
     */
    private static final String UNIT_CODE_KILOGRAM = "KGM";
    private static final String UNIT_CODE_ITEM = "C62";

    private final ServiceRepository serviceRepository;
    private final DtoConverter converter;
    private final ReviewService reviewService;
    private final GlobalSettingsService globalSettingsService;
    private final SiteUrlProperties siteUrl;

    // ---- Services catalogue ----

    /**
     * {@code ItemList} of the active, non-hidden catalogue, localised like {@code GET /api/services}.
     * An empty catalogue still yields a well-formed list ({@code numberOfItems: 0}).
     */
    @Transactional(readOnly = true)
    public Map<String, Object> servicesDocument(String lang) {
        List<com.nhcwash.backend.models.entities.Service> actives = serviceRepository.findAll().stream()
                // Same two filters as ServiceController#getAll — the public catalogue definition.
                .filter(s -> !s.isHiddenSystemService())
                .filter(s -> Boolean.TRUE.equals(s.getIsActive()))
                .toList();

        String companyName = companyNameOrNull();
        List<Map<String, Object>> elements = new ArrayList<>();
        int position = 1;
        for (com.nhcwash.backend.models.entities.Service entity : actives) {
            Map<String, Object> listItem = new LinkedHashMap<>();
            listItem.put("@type", "ListItem");
            listItem.put("position", position++);
            listItem.put("item", serviceNode(entity, converter.toServiceDto(entity, lang), companyName));
            elements.add(listItem);
        }

        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("@context", CONTEXT);
        doc.put("@type", "ItemList");
        siteUrl.absolute("/services").ifPresent(url -> doc.put("@id", url));
        doc.put("numberOfItems", elements.size());
        doc.put("itemListElement", elements);
        return doc;
    }

    private Map<String, Object> serviceNode(com.nhcwash.backend.models.entities.Service entity,
                                            ServiceDTO dto,
                                            String companyName) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("@type", "Service");
        // Fragment identifier on the public catalogue page; omitted entirely when no origin is configured.
        siteUrl.absolute("/services")
                .map(url -> url + "#service-" + entity.getServiceId())
                .ifPresent(url -> {
                    node.put("@id", url);
                    node.put("url", url);
                });
        putIfPresent(node, "name", dto.getName());
        putIfPresent(node, "description", dto.getDescription());
        if (companyName != null) {
            Map<String, Object> provider = new LinkedHashMap<>();
            provider.put("@type", BUSINESS_TYPE);
            provider.put("name", companyName);
            node.put("provider", provider);
        }
        node.put("offers", offerNode(entity));
        return node;
    }

    private Map<String, Object> offerNode(com.nhcwash.backend.models.entities.Service entity) {
        Map<String, Object> offer = new LinkedHashMap<>();
        offer.put("@type", "Offer");
        String price = money(entity.getBasePrice());
        if (price != null) {
            offer.put("price", price);
            offer.put("priceCurrency", CURRENCY);
        }
        offer.put("availability", "https://schema.org/InStock");
        if (price != null) {
            offer.put("priceSpecification", unitPriceSpecification(entity.getPricingUnit(), price));
        }
        // Minimum orderable quantity (e.g. 6 kg) — the standard way to state an order floor.
        Integer minQuantity = entity.getMinQuantity();
        if (minQuantity != null && minQuantity > 0) {
            Map<String, Object> eligible = new LinkedHashMap<>();
            eligible.put("@type", "QuantitativeValue");
            eligible.put("minValue", minQuantity);
            putIfPresent(eligible, "unitCode", unitCode(entity.getPricingUnit()));
            offer.put("eligibleQuantity", eligible);
        }
        return offer;
    }

    /**
     * {@code UnitPriceSpecification} is the only schema.org type that expresses "price <b>per</b>
     * unit": a bare {@code Offer.price} cannot distinguish 25 €/kg from 25 €/garment.
     */
    private Map<String, Object> unitPriceSpecification(PricingUnit unit, String price) {
        Map<String, Object> spec = new LinkedHashMap<>();
        spec.put("@type", "UnitPriceSpecification");
        spec.put("price", price);
        spec.put("priceCurrency", CURRENCY);
        String unitCode = unitCode(unit);
        putIfPresent(spec, "unitCode", unitCode);
        spec.put("unitText", unitText(unit));
        if (unitCode != null) {
            Map<String, Object> reference = new LinkedHashMap<>();
            reference.put("@type", "QuantitativeValue");
            reference.put("value", 1);
            reference.put("unitCode", unitCode);
            spec.put("referenceQuantity", reference);
        }
        return spec;
    }

    /** UN/CEFACT Common Code, or null for FLAT (no per-unit dimension) / unknown. */
    private static String unitCode(PricingUnit unit) {
        if (unit == null) {
            return null;
        }
        return switch (unit) {
            case PER_KG -> UNIT_CODE_KILOGRAM;
            case PER_ITEM -> UNIT_CODE_ITEM;
            case FLAT -> null;
        };
    }

    /** Human-readable fallback for consumers that ignore unitCode. */
    private static String unitText(PricingUnit unit) {
        if (unit == null) {
            return "item";
        }
        return switch (unit) {
            case PER_KG -> "kg";
            case PER_ITEM -> "item";
            case FLAT -> "flat";
        };
    }

    // ---- Reviews ----

    /**
     * The business node carrying its {@code aggregateRating} and the newest published reviews.
     * With zero published reviews the aggregate is omitted altogether (a 0-value rating is invalid
     * schema.org) and {@code review} is an empty array — still a well-formed document.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> reviewsDocument() {
        ReviewWallDTO wall = reviewService.listPublished(0, MAX_REVIEWS);

        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("@context", CONTEXT);
        doc.put("@type", BUSINESS_TYPE);
        siteUrl.absolute("/").ifPresent(url -> {
            doc.put("@id", url + "#business");
            doc.put("url", url);
        });
        putIfPresent(doc, "name", companyNameOrNull());

        ReviewSummaryDTO summary = wall == null ? null : wall.getSummary();
        if (summary != null && summary.getCount() > 0 && summary.getAverage() > 0) {
            Map<String, Object> aggregate = new LinkedHashMap<>();
            aggregate.put("@type", "AggregateRating");
            aggregate.put("ratingValue", rating(summary.getAverage()));
            aggregate.put("reviewCount", summary.getCount());
            aggregate.put("bestRating", BEST_RATING);
            aggregate.put("worstRating", WORST_RATING);
            doc.put("aggregateRating", aggregate);
        }

        List<Map<String, Object>> reviews = new ArrayList<>();
        List<ReviewPublicDTO> content = (wall == null || wall.getContent() == null) ? List.of() : wall.getContent();
        for (ReviewPublicDTO review : content) {
            if (review != null) {
                reviews.add(reviewNode(review));
            }
        }
        doc.put("review", reviews);
        return doc;
    }

    /** Strictly the fields {@code GET /api/reviews} already exposes — no email, no order, no identity. */
    private Map<String, Object> reviewNode(ReviewPublicDTO review) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("@type", "Review");
        if (review.getDisplayName() != null && !review.getDisplayName().isBlank()) {
            Map<String, Object> author = new LinkedHashMap<>();
            author.put("@type", "Person");
            author.put("name", review.getDisplayName());
            node.put("author", author);
        }
        Map<String, Object> ratingNode = new LinkedHashMap<>();
        ratingNode.put("@type", "Rating");
        ratingNode.put("ratingValue", review.getRating());
        ratingNode.put("bestRating", BEST_RATING);
        ratingNode.put("worstRating", WORST_RATING);
        node.put("reviewRating", ratingNode);
        putIfPresent(node, "datePublished", datePublished(review.getCreatedAt()));
        // reviewBody porte TOUJOURS le texte original, jamais une traduction automatique. Décision
        // délibérée, prise en même temps que la fonctionnalité de traduction à la demande des avis
        // (POST /api/reviews/{id}/translate) : schema.org attribue reviewBody à l'auteur nommé juste
        // au-dessus, et ce document est public, mis en cache et indexé. Y publier une traduction
        // machine reviendrait à prêter à une personne identifiée des mots qu'elle n'a pas écrits.
        // La traduction n'existe que dans l'interface, à la demande, étiquetée comme telle.
        putIfPresent(node, "reviewBody", review.getComment());
        return node;
    }

    /**
     * Day granularity, the conventional precision for {@code datePublished}. The stored timestamp
     * carries no zone, so publishing an offset would fabricate information; unparseable values are
     * omitted rather than guessed.
     */
    private static String datePublished(String createdAt) {
        if (createdAt == null || createdAt.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(createdAt).toLocalDate().toString();
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    // ---- Shared helpers ----

    private String companyNameOrNull() {
        var settings = globalSettingsService.getSettingsDto();
        if (settings == null || settings.getCompanyName() == null || settings.getCompanyName().isBlank()) {
            return null;
        }
        return settings.getCompanyName();
    }

    /**
     * Exact 2-decimal money, straight from the entity's {@code BigDecimal} (never the lossy
     * {@code Double} of ServiceDTO). {@code toPlainString()} is locale-independent by contract:
     * always a dot, never scientific notation.
     */
    private static String money(BigDecimal amount) {
        return amount == null ? null : amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** One decimal, emitted as a string so no binary-floating-point artefact can leak into the document. */
    private static String rating(double average) {
        return BigDecimal.valueOf(average).setScale(1, RoundingMode.HALF_UP).toPlainString();
    }

    private static void putIfPresent(Map<String, Object> target, String key, String value) {
        if (value != null && !value.isBlank()) {
            target.put(key, value);
        }
    }
}
