package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nhcwash.backend.configs.SiteUrlProperties;
import com.nhcwash.backend.models.dtos.GlobalSettingsDto;
import com.nhcwash.backend.models.dtos.ReviewPublicDTO;
import com.nhcwash.backend.models.dtos.ReviewSummaryDTO;
import com.nhcwash.backend.models.dtos.ReviewWallDTO;
import com.nhcwash.backend.models.dtos.ServiceDTO;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.enumerations.PricingUnit;
import com.nhcwash.backend.repositories.ServiceRepository;

/**
 * Cover for the JSON-LD projection: what the documents must contain, and — just as important —
 * what they must NOT (no localhost identifiers, no unpublished review, no inactive service,
 * no floating-point money, no zero-valued aggregate rating).
 */
@ExtendWith(MockitoExtension.class)
class LinkedDataServiceTest {

    @Mock private ServiceRepository serviceRepository;
    @Mock private DtoConverter converter;
    @Mock private ReviewService reviewService;
    @Mock private GlobalSettingsService globalSettingsService;

    /** Built per test so each can choose whether a public origin is configured. */
    private LinkedDataService serviceWithBaseUrl(String baseUrl) {
        return new LinkedDataService(serviceRepository, converter, reviewService,
                globalSettingsService, new SiteUrlProperties(baseUrl));
    }

    @BeforeEach
    void stubSettings() {
        GlobalSettingsDto settings = new GlobalSettingsDto();
        settings.setCompanyName("NHCWash");
        lenient().when(globalSettingsService.getSettingsDto()).thenReturn(settings);
    }

    // ---- fixtures ----

    private static com.nhcwash.backend.models.entities.Service entity(
            Long id, String name, BigDecimal price, PricingUnit unit, boolean active) {
        com.nhcwash.backend.models.entities.Service s = new com.nhcwash.backend.models.entities.Service();
        s.setServiceId(id);
        s.setName(name);
        s.setBasePrice(price);
        s.setPricingUnit(unit);
        s.setIsActive(active);
        return s;
    }

    private void stubDto(com.nhcwash.backend.models.entities.Service entity, String lang,
                         String name, String description) {
        ServiceDTO dto = new ServiceDTO();
        dto.setId(entity.getServiceId());
        dto.setName(name);
        dto.setDescription(description);
        when(converter.toServiceDto(eq(entity), eq(lang))).thenReturn(dto);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> firstItem(Map<String, Object> document) {
        List<Map<String, Object>> elements = (List<Map<String, Object>>) document.get("itemListElement");
        return (Map<String, Object>) elements.get(0).get("item");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> nested(Map<String, Object> node, String... path) {
        Map<String, Object> current = node;
        for (String key : path) {
            current = (Map<String, Object>) current.get(key);
        }
        return current;
    }

    // ---- services document ----

    @Test
    void servicesDocumentCarriesContextAndItemList() {
        var laundry = entity(1L, "Linge au kilo", new BigDecimal("12.50"), PricingUnit.PER_KG, true);
        when(serviceRepository.findAll()).thenReturn(List.of(laundry));
        stubDto(laundry, "fr", "Linge au kilo", "Lavage, séchage et pliage.");

        Map<String, Object> doc = serviceWithBaseUrl("").servicesDocument("fr");

        assertThat(doc.get("@context")).isEqualTo("https://schema.org");
        assertThat(doc.get("@type")).isEqualTo("ItemList");
        assertThat(doc.get("numberOfItems")).isEqualTo(1);
        Map<String, Object> item = firstItem(doc);
        assertThat(item.get("@type")).isEqualTo("Service");
        assertThat(item.get("name")).isEqualTo("Linge au kilo");
        assertThat(item.get("description")).isEqualTo("Lavage, séchage et pliage.");
        assertThat(nested(item, "provider").get("name")).isEqualTo("NHCWash");
    }

    @Test
    void onlyActiveAndNonHiddenServicesArelisted() {
        var active = entity(1L, "Repassage", new BigDecimal("3.00"), PricingUnit.PER_ITEM, true);
        var inactive = entity(2L, "Retiré du catalogue", new BigDecimal("4.00"), PricingUnit.PER_ITEM, false);
        var hidden = entity(3L, "Frais de livraison", new BigDecimal("5.00"), PricingUnit.FLAT, true);
        hidden.setSystemCode("DELIVERY_FEE"); // isHiddenSystemService() == true
        when(serviceRepository.findAll()).thenReturn(List.of(active, inactive, hidden));
        stubDto(active, "fr", "Repassage", null);

        Map<String, Object> doc = serviceWithBaseUrl("").servicesDocument("fr");

        assertThat(doc.get("numberOfItems")).isEqualTo(1);
        assertThat(firstItem(doc).get("name")).isEqualTo("Repassage");
        // The excluded ones were never even converted.
        verify(converter).toServiceDto(any(), eq("fr"));
    }

    @Test
    void localisationIsDelegatedToTheExistingConverter() {
        var laundry = entity(1L, "Linge au kilo", new BigDecimal("12.50"), PricingUnit.PER_KG, true);
        when(serviceRepository.findAll()).thenReturn(List.of(laundry));
        stubDto(laundry, "nl", "Was per kilo", "Wassen, drogen en vouwen.");

        Map<String, Object> doc = serviceWithBaseUrl("").servicesDocument("nl");

        assertThat(firstItem(doc).get("name")).isEqualTo("Was per kilo");
        assertThat(firstItem(doc).get("description")).isEqualTo("Wassen, drogen en vouwen.");
        verify(converter).toServiceDto(laundry, "nl");
    }

    @Test
    void perKilogramPricingUsesTheKilogramUnitCode() {
        var laundry = entity(1L, "Linge au kilo", new BigDecimal("12.5"), PricingUnit.PER_KG, true);
        laundry.setMinQuantity(6);
        when(serviceRepository.findAll()).thenReturn(List.of(laundry));
        stubDto(laundry, "fr", "Linge au kilo", null);

        Map<String, Object> offer = nested(firstItem(serviceWithBaseUrl("").servicesDocument("fr")), "offers");

        assertThat(offer.get("price")).isEqualTo("12.50");
        assertThat(offer.get("priceCurrency")).isEqualTo("EUR");
        Map<String, Object> spec = nested(offer, "priceSpecification");
        assertThat(spec.get("@type")).isEqualTo("UnitPriceSpecification");
        assertThat(spec.get("unitCode")).isEqualTo("KGM");
        assertThat(spec.get("unitText")).isEqualTo("kg");
        assertThat(nested(spec, "referenceQuantity").get("unitCode")).isEqualTo("KGM");
        Map<String, Object> eligible = nested(offer, "eligibleQuantity");
        assertThat(eligible.get("minValue")).isEqualTo(6);
        assertThat(eligible.get("unitCode")).isEqualTo("KGM");
    }

    @Test
    void perItemPricingUsesTheUnitaryUnitCodeAndOmitsEligibleQuantityWithoutMinimum() {
        var shirt = entity(1L, "Chemise", new BigDecimal("3.20"), PricingUnit.PER_ITEM, true);
        when(serviceRepository.findAll()).thenReturn(List.of(shirt));
        stubDto(shirt, "fr", "Chemise", null);

        Map<String, Object> offer = nested(firstItem(serviceWithBaseUrl("").servicesDocument("fr")), "offers");

        assertThat(nested(offer, "priceSpecification").get("unitCode")).isEqualTo("C62");
        assertThat(nested(offer, "priceSpecification").get("unitText")).isEqualTo("item");
        assertThat(offer).doesNotContainKey("eligibleQuantity");
    }

    @Test
    void flatPricingCarriesNoUnitCode() {
        var flat = entity(1L, "Forfait", new BigDecimal("15.00"), PricingUnit.FLAT, true);
        when(serviceRepository.findAll()).thenReturn(List.of(flat));
        stubDto(flat, "fr", "Forfait", null);

        Map<String, Object> spec = nested(
                nested(firstItem(serviceWithBaseUrl("").servicesDocument("fr")), "offers"), "priceSpecification");

        assertThat(spec).doesNotContainKey("unitCode");
        assertThat(spec).doesNotContainKey("referenceQuantity");
        assertThat(spec.get("unitText")).isEqualTo("flat");
    }

    @Test
    void moneyIsExactAndLocaleIndependent() {
        var awkward = entity(1L, "Prix", new BigDecimal("0.1"), PricingUnit.PER_ITEM, true);
        when(serviceRepository.findAll()).thenReturn(List.of(awkward));
        stubDto(awkward, "fr", "Prix", null);

        Object price = nested(firstItem(serviceWithBaseUrl("").servicesDocument("fr")), "offers").get("price");

        assertThat(price).isInstanceOf(String.class).isEqualTo("0.10");
        assertThat((String) price).doesNotContain(",");
    }

    @Test
    void emptyCatalogueStillYieldsAWellFormedList() {
        when(serviceRepository.findAll()).thenReturn(List.of());

        Map<String, Object> doc = serviceWithBaseUrl("").servicesDocument("fr");

        assertThat(doc.get("@context")).isEqualTo("https://schema.org");
        assertThat(doc.get("numberOfItems")).isEqualTo(0);
        assertThat((List<?>) doc.get("itemListElement")).isEmpty();
        assertThat(doc).doesNotContainValue(null);
    }

    // ---- base URL behaviour ----

    @Test
    void identifiersAreOmittedWhenNoPublicOriginIsConfigured() {
        var shirt = entity(7L, "Chemise", new BigDecimal("3.20"), PricingUnit.PER_ITEM, true);
        when(serviceRepository.findAll()).thenReturn(List.of(shirt));
        stubDto(shirt, "fr", "Chemise", null);

        for (String unset : new String[] { "", "   ", null }) {
            Map<String, Object> doc = serviceWithBaseUrl(unset).servicesDocument("fr");
            assertThat(doc).doesNotContainKey("@id");
            assertThat(firstItem(doc)).doesNotContainKeys("@id", "url");
        }
    }

    @Test
    void identifiersAreMintedWhenAPublicOriginIsConfigured() {
        var shirt = entity(7L, "Chemise", new BigDecimal("3.20"), PricingUnit.PER_ITEM, true);
        when(serviceRepository.findAll()).thenReturn(List.of(shirt));
        stubDto(shirt, "fr", "Chemise", null);

        // Trailing slash must not produce a double slash.
        Map<String, Object> doc = serviceWithBaseUrl("https://www.nhcwash.com/").servicesDocument("fr");

        assertThat(doc.get("@id")).isEqualTo("https://www.nhcwash.com/services");
        assertThat(firstItem(doc).get("@id")).isEqualTo("https://www.nhcwash.com/services#service-7");
        assertThat(firstItem(doc).get("url")).isEqualTo("https://www.nhcwash.com/services#service-7");
    }

    // ---- reviews document ----

    private static ReviewPublicDTO review(int rating, String comment, String displayName, String createdAt) {
        ReviewPublicDTO dto = new ReviewPublicDTO();
        dto.setRating(rating);
        dto.setComment(comment);
        dto.setDisplayName(displayName);
        dto.setCreatedAt(createdAt);
        return dto;
    }

    private static ReviewWallDTO wall(List<ReviewPublicDTO> content, double average, long count) {
        ReviewWallDTO w = new ReviewWallDTO();
        w.setContent(content);
        w.setSummary(new ReviewSummaryDTO(average, count));
        return w;
    }

    @Test
    void reviewsDocumentHangsRatingsOffTheBusinessNode() {
        when(reviewService.listPublished(eq(0), anyInt())).thenReturn(
                wall(List.of(review(5, "Impeccable.", "Marie D.", "2026-07-29T13:51:30.067947")), 4.6, 90));

        Map<String, Object> doc = serviceWithBaseUrl("https://www.nhcwash.com").reviewsDocument();

        assertThat(doc.get("@context")).isEqualTo("https://schema.org");
        assertThat(doc.get("@type")).isEqualTo("DryCleaningOrLaundry");
        assertThat(doc.get("@id")).isEqualTo("https://www.nhcwash.com/#business");
        assertThat(doc.get("name")).isEqualTo("NHCWash");

        Map<String, Object> aggregate = nested(doc, "aggregateRating");
        assertThat(aggregate.get("@type")).isEqualTo("AggregateRating");
        assertThat(aggregate.get("ratingValue")).isEqualTo("4.6");
        assertThat(aggregate.get("reviewCount")).isEqualTo(90L);
        assertThat(aggregate.get("bestRating")).isEqualTo(5);
        assertThat(aggregate.get("worstRating")).isEqualTo(1);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> reviews = (List<Map<String, Object>>) doc.get("review");
        assertThat(reviews).hasSize(1);
        assertThat(reviews.get(0).get("@type")).isEqualTo("Review");
        assertThat(reviews.get(0).get("reviewBody")).isEqualTo("Impeccable.");
        assertThat(reviews.get(0).get("datePublished")).isEqualTo("2026-07-29");
        assertThat(nested(reviews.get(0), "author").get("name")).isEqualTo("Marie D.");
        assertThat(nested(reviews.get(0), "reviewRating").get("ratingValue")).isEqualTo(5);
    }

    @Test
    void onlyPublishedReviewsAreRead() {
        when(reviewService.listPublished(eq(0), anyInt())).thenReturn(wall(List.of(), 0.0, 0));

        serviceWithBaseUrl("").reviewsDocument();

        // The published-only + newest-first selection stays owned by ReviewService, never re-implemented.
        verify(reviewService).listPublished(0, LinkedDataService.MAX_REVIEWS);
    }

    @Test
    void reviewNodesExposeNoDataBeyondThePublicWall() {
        when(reviewService.listPublished(eq(0), anyInt())).thenReturn(
                wall(List.of(review(4, "Bon service.", "Lucas C.", "2026-07-28T09:00:00")), 4.0, 1));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> reviews =
                (List<Map<String, Object>>) serviceWithBaseUrl("").reviewsDocument().get("review");

        assertThat(reviews.get(0)).containsOnlyKeys(
                "@type", "author", "reviewRating", "datePublished", "reviewBody");
        assertThat(nested(reviews.get(0), "author")).containsOnlyKeys("@type", "name");
    }

    @Test
    void aggregateRatingIsOmittedWhenThereAreNoPublishedReviews() {
        when(reviewService.listPublished(eq(0), anyInt())).thenReturn(wall(List.of(), 0.0, 0));

        Map<String, Object> doc = serviceWithBaseUrl("").reviewsDocument();

        // A 0-value rating is invalid schema.org — the node must be absent, not empty.
        assertThat(doc).doesNotContainKey("aggregateRating");
        assertThat((List<?>) doc.get("review")).isEmpty();
        assertThat(doc.get("@context")).isEqualTo("https://schema.org");
        assertThat(doc).doesNotContainValue(null);
    }

    @Test
    void unparseableOrMissingReviewDateIsOmittedRatherThanGuessed() {
        when(reviewService.listPublished(eq(0), anyInt())).thenReturn(
                wall(List.of(review(5, "Top.", "Ana B.", "pas-une-date"), review(5, "Top.", "Ana B.", null)), 5.0, 2));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> reviews =
                (List<Map<String, Object>>) serviceWithBaseUrl("").reviewsDocument().get("review");

        assertThat(reviews.get(0)).doesNotContainKey("datePublished");
        assertThat(reviews.get(1)).doesNotContainKey("datePublished");
    }
}
