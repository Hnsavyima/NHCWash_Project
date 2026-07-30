package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.nhcwash.backend.configs.SiteUrlProperties;
import com.nhcwash.backend.models.dtos.GlobalSettingsDto;
import com.nhcwash.backend.models.dtos.ReviewPublicDTO;
import com.nhcwash.backend.models.dtos.ReviewSummaryDTO;
import com.nhcwash.backend.models.dtos.ReviewWallDTO;

/**
 * Atom conformance + the safety properties that matter when user-written text is published as XML.
 * Every assertion parses the rendered feed with a real parser rather than matching on strings.
 */
@ExtendWith(MockitoExtension.class)
class AtomFeedServiceTest {

    private static final String ATOM_NS = "http://www.w3.org/2005/Atom";
    private static final String ORIGIN = "https://www.nhcwash.com";

    @Mock private ReviewService reviewService;
    @Mock private GlobalSettingsService globalSettingsService;

    @BeforeEach
    void stubSettings() {
        GlobalSettingsDto settings = new GlobalSettingsDto();
        settings.setCompanyName("NHCWash");
        lenient().when(globalSettingsService.getSettingsDto()).thenReturn(settings);
    }

    private AtomFeedService feedService(String baseUrl, String zone) {
        AtomFeedService service = new AtomFeedService(
                reviewService, globalSettingsService, new SiteUrlProperties(baseUrl));
        ReflectionTestUtils.setField(service, "configuredZone", zone);
        return service;
    }

    private AtomFeedService feedService() {
        return feedService(ORIGIN, "Europe/Brussels");
    }

    // ---- fixtures ----

    private static ReviewPublicDTO review(long id, int rating, String comment, String name, String createdAt) {
        ReviewPublicDTO dto = new ReviewPublicDTO();
        dto.setId(id);
        dto.setRating(rating);
        dto.setComment(comment);
        dto.setDisplayName(name);
        dto.setCreatedAt(createdAt);
        return dto;
    }

    private void stubReviews(ReviewPublicDTO... reviews) {
        ReviewWallDTO wall = new ReviewWallDTO();
        wall.setContent(List.of(reviews));
        wall.setSummary(new ReviewSummaryDTO(reviews.length == 0 ? 0.0 : 4.5, reviews.length));
        when(reviewService.listPublished(eq(0), anyInt())).thenReturn(wall);
    }

    /** Parses with a real XML parser — a malformed feed fails here, not on a string assertion. */
    private static Document parse(String xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static List<Element> children(Element parent, String name) {
        NodeList nodes = parent.getElementsByTagNameNS(ATOM_NS, name);
        return java.util.stream.IntStream.range(0, nodes.getLength())
                .mapToObj(i -> (Element) nodes.item(i))
                .toList();
    }

    private static String childText(Element parent, String name) {
        List<Element> found = children(parent, name);
        return found.isEmpty() ? null : found.get(0).getTextContent();
    }

    // ---- Atom conformance ----

    @Test
    void feedIsWellFormedAndCarriesTheRequiredFeedLevelElements() throws Exception {
        stubReviews(review(9, 5, "Impeccable.", "Marie D.", "2026-07-29T13:51:30"));

        Document doc = parse(feedService().render());
        Element feed = doc.getDocumentElement();

        assertThat(feed.getLocalName()).isEqualTo("feed");
        assertThat(feed.getNamespaceURI()).isEqualTo(ATOM_NS);
        assertThat(childText(feed, "id")).isEqualTo(ORIGIN + "/feed.atom");
        assertThat(childText(feed, "title")).isEqualTo("NHCWash — Avis clients");
        assertThat(childText(feed, "updated")).isNotBlank();

        Element self = children(feed, "link").stream()
                .filter(l -> "self".equals(l.getAttribute("rel"))).findFirst().orElseThrow();
        assertThat(self.getAttribute("href")).isEqualTo(ORIGIN + "/feed.atom");
        assertThat(self.getAttribute("type")).isEqualTo("application/atom+xml");
    }

    @Test
    void selfLinkTracksTheConfiguredOriginRatherThanAnyServingHost() throws Exception {
        stubReviews(review(9, 5, "Impeccable.", "Marie D.", "2026-07-29T13:51:30"));

        // RFC 4287: rel="self" is the feed's PREFERRED retrieval URI — the public URL, not whatever
        // internal host served the call. Changing the configured origin must move it.
        Document doc = parse(feedService("https://pressing.example.org", "Europe/Brussels").render());
        Element self = children(doc.getDocumentElement(), "link").stream()
                .filter(l -> "self".equals(l.getAttribute("rel"))).findFirst().orElseThrow();

        assertThat(self.getAttribute("href")).isEqualTo("https://pressing.example.org/feed.atom");
        assertThat(childText(doc.getDocumentElement(), "id")).isEqualTo("https://pressing.example.org/feed.atom");
    }

    @Test
    void everyEntryCarriesTheRequiredEntryLevelElements() throws Exception {
        stubReviews(review(9, 4, "Bon service.", "Lucas C.", "2026-07-28T09:00:00"));

        Element entry = children(parse(feedService().render()).getDocumentElement(), "entry")
                .get(0);

        assertThat(childText(entry, "id")).isEqualTo(ORIGIN + "/#review-9");
        assertThat(childText(entry, "title")).isEqualTo("4/5 — Lucas C.");
        assertThat(childText(entry, "updated")).isEqualTo("2026-07-28T09:00:00+02:00");
        assertThat(childText(entry, "published")).isEqualTo("2026-07-28T09:00:00+02:00");
        assertThat(childText(entry, "content")).isEqualTo("Bon service.");
        assertThat(childText(entry, "name")).isEqualTo("Lucas C.");
    }

    @Test
    void entriesAppearNewestFirstAndAreCappedAtTheReviewWallPageSize() throws Exception {
        stubReviews(review(3, 5, "c", "C.", "2026-07-29T10:00:00"),
                    review(2, 4, "b", "B.", "2026-07-28T10:00:00"),
                    review(1, 3, "a", "A.", "2026-07-27T10:00:00"));

        List<Element> entries = children(
                parse(feedService().render()).getDocumentElement(), "entry");

        assertThat(entries).hasSize(3);
        assertThat(childText(entries.get(0), "id")).endsWith("#review-3");
        assertThat(childText(entries.get(2), "id")).endsWith("#review-1");
        // Selection and ordering stay owned by ReviewService — never re-implemented here.
        verify(reviewService).listPublished(0, ReviewService.MAX_PAGE_SIZE);
        assertThat(AtomFeedService.MAX_ENTRIES).isEqualTo(50);
    }

    @Test
    void titleFallsBackToTheRatingAloneWhenNoDisplayNameExists() throws Exception {
        stubReviews(review(9, 5, "Rien à dire.", "  ", "2026-07-29T13:00:00"));

        Element entry = children(parse(feedService().render()).getDocumentElement(), "entry")
                .get(0);

        assertThat(childText(entry, "title")).isEqualTo("5/5");
        assertThat(children(entry, "author")).isEmpty(); // feed-level author covers Atom validity
    }

    @Test
    void noXmlLangIsDeclaredAnywhere() throws Exception {
        stubReviews(review(9, 5, "Prima!", "Jeroen V.", "2026-07-29T13:00:00"));

        String xml = feedService().render();

        // It would be inherited by atom:content and assert one language over bodies written in four.
        assertThat(xml).doesNotContain("xml:lang");
        assertThat(parse(xml).getDocumentElement().hasAttribute("xml:lang")).isFalse();
    }

    // ---- Constraint F: user-generated text in XML ----

    @Test
    void xmlMetacharactersAccentsAndEmojiSurviveTheRoundTripIntact() throws Exception {
        String hostile = "R&D <script>alert(\"x\")</script> 'quotes' & \"doubles\" — éàüçñ 😀 5 > 3 < 7";
        stubReviews(review(9, 5, hostile, "Zoë <O'Br&ien> 😀", "2026-07-29T13:00:00"));

        String xml = feedService().render();
        Document doc = parse(xml); // a broken or injectable feed fails to parse here

        Element entry = children(doc.getDocumentElement(), "entry").get(0);
        // The text comes back byte-identical, and the markup never became markup.
        assertThat(childText(entry, "content")).isEqualTo(hostile);
        assertThat(childText(entry, "name")).isEqualTo("Zoë <O'Br&ien> 😀");
        assertThat(childText(entry, "title")).isEqualTo("5/5 — Zoë <O'Br&ien> 😀");
        // No script element was smuggled into the document.
        assertThat(doc.getElementsByTagName("script").getLength()).isZero();
        // Raw serialisation really did escape rather than emit the characters literally.
        assertThat(xml).contains("&amp;").contains("&lt;script&gt;");
        assertThat(xml).doesNotContain("<script>");
    }

    @Test
    void xmlForbiddenControlCharactersAreStrippedSoTheDocumentStaysParseable() throws Exception {
        //  - are illegal in XML 1.0; escaping does NOT save them — a Transformer emits them
        // verbatim and the result is unparseable.
        String withControls = "Bien  reçu !";
        stubReviews(review(9, 5, withControls, "Ana B.", "2026-07-29T13:00:00"));

        Document doc = parse(feedService().render()); // would throw if not stripped

        assertThat(childText(children(doc.getDocumentElement(), "entry").get(0), "content"))
                .isEqualTo("Bien reçu !");
    }

    @Test
    void controlCharacterStrippingNeverSplitsASurrogatePair() {
        // Iteration is by code point, so an astral-plane emoji survives whole.
        assertThat(AtomFeedService.safeText("a😀b ")).isEqualTo("a😀b");
        assertThat(AtomFeedService.safeText("😀").codePointCount(0, 2)).isEqualTo(1);
        assertThat(AtomFeedService.safeText(null)).isEmpty();
    }

    // ---- Timestamps ----

    @Test
    void daylightSavingIsResolvedPerTimestampRatherThanFixed() throws Exception {
        stubReviews(review(2, 5, "été", "Été T.", "2026-07-15T12:00:00"),
                    review(1, 5, "hiver", "Hiver T.", "2026-01-15T12:00:00"));

        List<Element> entries = children(
                parse(feedService().render()).getDocumentElement(), "entry");

        assertThat(childText(entries.get(0), "published")).isEqualTo("2026-07-15T12:00:00+02:00"); // CEST
        assertThat(childText(entries.get(1), "published")).isEqualTo("2026-01-15T12:00:00+01:00"); // CET
    }

    @Test
    void theConfiguredZoneIsHonoured() throws Exception {
        stubReviews(review(1, 5, "ok", "A.", "2026-07-15T12:00:00"));

        String xml = feedService(ORIGIN, "UTC").render();

        assertThat(childText(children(parse(xml).getDocumentElement(), "entry").get(0), "published"))
                .isEqualTo("2026-07-15T12:00:00Z");
    }

    @Test
    void anInvalidZoneFallsBackToBrusselsInsteadOfFailing() throws Exception {
        stubReviews(review(1, 5, "ok", "A.", "2026-07-15T12:00:00"));

        String xml = feedService(ORIGIN, "Mars/Olympus_Mons").render();

        assertThat(childText(children(parse(xml).getDocumentElement(), "entry").get(0), "published"))
                .isEqualTo("2026-07-15T12:00:00+02:00");
    }

    // ---- Edge cases ----

    @Test
    void anEmptyWallStillYieldsAValidAtomDocument() throws Exception {
        stubReviews();

        Document doc = parse(feedService().render());
        Element feed = doc.getDocumentElement();

        assertThat(children(feed, "entry")).isEmpty();
        assertThat(childText(feed, "id")).isEqualTo(ORIGIN + "/feed.atom");
        assertThat(childText(feed, "title")).isNotBlank();
        // Mandatory at feed level with nothing to derive it from: the single synthesised timestamp.
        assertThat(childText(feed, "updated")).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}[+-]\\d{2}:\\d{2}");
    }

    @Test
    void anUnconfiguredOriginIsNotPublishableAndRenderingIsRefused() {
        for (String unset : new String[] { "", "   ", null }) {
            AtomFeedService service = feedService(unset, "Europe/Brussels");
            assertThat(service.isPublishable()).isFalse();
            // Atom REQUIRES atom:id: there is nothing valid to publish, so refuse rather than invent.
            assertThatThrownBy(() -> service.render())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("nhcwash.site.base-url");
        }
        assertThat(feedService().isPublishable()).isTrue();
    }
}
