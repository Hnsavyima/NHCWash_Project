package com.nhcwash.backend.services;

import java.io.StringWriter;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import com.nhcwash.backend.configs.SiteUrlProperties;
import com.nhcwash.backend.models.dtos.ReviewPublicDTO;
import com.nhcwash.backend.models.dtos.ReviewWallDTO;

import lombok.RequiredArgsConstructor;

/**
 * Atom 1.0 feed of the published customer reviews.
 *
 * <p>The document is assembled as a DOM and serialised by the JDK's {@code Transformer}, so escaping
 * is <b>structural</b>: review text is set as a text node and the serialiser is responsible for
 * {@code & < > " '}. No string concatenation is used anywhere, which is what makes user-written
 * comments safe to publish here.
 *
 * <p>Selection of the published, newest-first reviews stays owned by {@link ReviewService}; this
 * class only re-serialises what {@code GET /api/reviews} already exposes.
 */
@Service
@RequiredArgsConstructor
public class AtomFeedService {

    private static final Logger log = LoggerFactory.getLogger(AtomFeedService.class);

    private static final String ATOM_NS = "http://www.w3.org/2005/Atom";
    private static final String FEED_PATH = "/feed.atom";
    private static final String DEFAULT_ZONE = "Europe/Brussels";
    /** Same bound as the public review wall and the JSON-LD projection. */
    static final int MAX_ENTRIES = ReviewService.MAX_PAGE_SIZE;

    private final ReviewService reviewService;
    private final GlobalSettingsService globalSettingsService;
    private final SiteUrlProperties siteUrl;

    /**
     * Zone used to interpret the stored zone-less timestamps.
     *
     * <p><b>This is an interpretation, not a recovered fact.</b> {@code Review.createdAt} is written
     * as {@code LocalDateTime.now()}, i.e. the wall clock of the JVM's default zone, and no offset is
     * persisted. The business is in Schaerbeek and the project already treats Europe/Brussels as its
     * business zone (see {@code DevDataSeeder}), so that is the reading that makes the stored number
     * mean what it meant when written. Assuming UTC would silently shift every timestamp by one or
     * two hours. Overridable via {@code nhcwash.site.timezone} should the deployment zone differ.
     */
    @Value("${nhcwash.site.timezone:" + DEFAULT_ZONE + "}")
    private String configuredZone;

    /** Resolved once per call; an unusable zone id degrades to the default rather than failing startup. */
    private ZoneId zone() {
        try {
            return ZoneId.of(configuredZone);
        } catch (Exception ex) {
            log.warn("Zone '{}' invalide pour nhcwash.site.timezone — repli sur {}", configuredZone, DEFAULT_ZONE);
            return ZoneId.of(DEFAULT_ZONE);
        }
    }

    /**
     * False when no public origin is configured. Atom REQUIRES {@code atom:id} on the feed and on
     * every entry, so — unlike the JSON-LD documents, where a missing {@code @id} is simply omitted —
     * there is nothing valid to publish. Feed readers store entry ids permanently and deduplicate on
     * them, so a placeholder identity would pollute every subscriber irreversibly; the caller must
     * refuse to serve instead.
     */
    public boolean isPublishable() {
        return siteUrl.isConfigured();
    }

    /**
     * Renders the feed.
     *
     * <p>{@code link rel="self"} is built from the configured public origin rather than from the
     * incoming request: RFC 4287 defines it as the feed's <i>preferred</i> retrieval URI, which is the
     * public URL, not whatever internal scheme/host happened to serve this call. Deriving it from the
     * request would leak an internal host into a published document whenever
     * {@code server.forward-headers-strategy} is unset. The origin is guaranteed present here — the
     * caller refuses with 503 otherwise — so the value is deterministic.
     *
     * @throws IllegalStateException if called while {@link #isPublishable()} is false.
     */
    @Transactional(readOnly = true)
    public String render() {
        String origin = siteUrl.baseUrl().orElseThrow(() -> new IllegalStateException(
                "nhcwash.site.base-url non configuré : le flux Atom ne peut pas être publié sans identifiants stables."));
        ZoneId zone = zone();

        ReviewWallDTO wall = reviewService.listPublished(0, MAX_ENTRIES);
        List<ReviewPublicDTO> reviews = (wall == null || wall.getContent() == null) ? List.of() : wall.getContent();

        Document doc = newDocument();
        Element feed = doc.createElementNS(ATOM_NS, "feed");
        doc.appendChild(feed);

        // Deliberately NO xml:lang: it would be inherited by atom:content, asserting one language over
        // review bodies written in any of the four the site serves. The language of a given review is
        // not stored, so any declared value would be a false claim.
        //
        // Ce flux publie AUSSI toujours le texte original, jamais une traduction automatique — décision
        // prise en même temps que la traduction à la demande des avis (POST /api/reviews/{id}/translate),
        // et non un oubli. Deux raisons : une entrée Atom attribue son contenu à l'author qu'elle nomme,
        // et le format n'offre ici aucun moyen de signaler « traduit automatiquement » à un lecteur de
        // flux (pas de langue par entrée, et published == updated, cf. plus bas). Une entrée traduite
        // serait indiscernable d'un avis écrit par la personne citée.

        String companyName = companyNameOrNull();
        String feedTitle = companyName == null ? "Avis clients" : companyName + " — Avis clients";

        appendText(doc, feed, "id", origin + FEED_PATH);
        appendText(doc, feed, "title", feedTitle);
        appendText(doc, feed, "updated", mostRecentUpdate(reviews, zone));
        appendLink(doc, feed, "self", origin + FEED_PATH, "application/atom+xml");
        appendLink(doc, feed, "alternate", origin + "/", "text/html");
        // Feed-level author: Atom's fallback for any entry that carries none (anonymised display names
        // are normally present, but the feed must stay valid if one is blank).
        Element author = doc.createElementNS(ATOM_NS, "author");
        appendText(doc, author, "name", companyName != null ? companyName : hostOf(origin));
        feed.appendChild(author);

        for (ReviewPublicDTO review : reviews) {
            if (review != null) {
                feed.appendChild(entryElement(doc, review, origin, zone));
            }
        }
        return serialise(doc);
    }

    private Element entryElement(Document doc, ReviewPublicDTO review, String origin, ZoneId zone) {
        Element entry = doc.createElementNS(ATOM_NS, "entry");
        String entryId = origin + "/#review-" + review.getId();
        String timestamp = rfc3339(review.getCreatedAt(), zone);

        appendText(doc, entry, "id", entryId);
        appendText(doc, entry, "title", entryTitle(review));
        // published == updated: ReviewPublicDTO exposes no updatedAt, and widening that public DTO is
        // out of bounds. Consequence: an edited review does not re-surface in feed readers.
        appendText(doc, entry, "updated", timestamp);
        appendText(doc, entry, "published", timestamp);
        if (isPresent(review.getDisplayName())) {
            Element author = doc.createElementNS(ATOM_NS, "author");
            appendText(doc, author, "name", review.getDisplayName());
            entry.appendChild(author);
        }
        appendLink(doc, entry, "alternate", entryId, "text/html");
        // type="text" — the comment is plain text, so the serialiser escapes it rather than us
        // trusting it as markup.
        Element content = doc.createElementNS(ATOM_NS, "content");
        content.setAttribute("type", "text");
        content.setTextContent(safeText(review.getComment()));
        entry.appendChild(content);
        return entry;
    }

    /**
     * Synthesised from rating + display name only — both already public. The comment is deliberately
     * not used: truncating free text risks splitting an emoji's surrogate pair or a combining accent.
     */
    private static String entryTitle(ReviewPublicDTO review) {
        String rating = review.getRating() + "/5";
        return isPresent(review.getDisplayName()) ? rating + " — " + review.getDisplayName() : rating;
    }

    /** Feed-level updated: the newest entry, or — with no entries — now, the one synthesised timestamp. */
    private String mostRecentUpdate(List<ReviewPublicDTO> reviews, ZoneId zone) {
        for (ReviewPublicDTO review : reviews) {
            if (review != null && parse(review.getCreatedAt()) != null) {
                return rfc3339(review.getCreatedAt(), zone); // list is already newest-first
            }
        }
        return ZonedDateTime.now(zone).truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    /**
     * RFC 3339 with a real offset. {@link ZonedDateTime} resolves DST itself, so a July timestamp
     * yields {@code +02:00} and a January one {@code +01:00} — a fixed offset would get one wrong.
     */
    private String rfc3339(String createdAt, ZoneId zone) {
        LocalDateTime local = parse(createdAt);
        LocalDateTime effective = local != null ? local : LocalDateTime.now(zone);
        return effective.atZone(zone)
                .truncatedTo(ChronoUnit.SECONDS)
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    private static LocalDateTime parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    // ---- DOM plumbing ----

    private static Document newDocument() {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setNamespaceAware(true);
            return factory.newDocumentBuilder().newDocument();
        } catch (ParserConfigurationException ex) {
            throw new IllegalStateException("Impossible d'initialiser le constructeur XML du flux Atom", ex);
        }
    }

    private static void appendText(Document doc, Element parent, String name, String value) {
        Element element = doc.createElementNS(ATOM_NS, name);
        element.setTextContent(safeText(value));
        parent.appendChild(element);
    }

    private static void appendLink(Document doc, Element parent, String rel, String href, String type) {
        Element link = doc.createElementNS(ATOM_NS, "link");
        link.setAttribute("rel", rel);
        link.setAttribute("href", safeText(href));
        link.setAttribute("type", type);
        parent.appendChild(link);
    }

    private static String serialise(Document doc) {
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            Transformer transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(doc), new StreamResult(writer));
            return writer.toString();
        } catch (TransformerException ex) {
            throw new IllegalStateException("Échec de sérialisation du flux Atom", ex);
        }
    }

    /**
     * Drops code points that XML 1.0 forbids (most C0 controls). Correct escaping does NOT protect
     * against these: a {@code Transformer} serialises e.g. {@code } verbatim and produces a
     * document no parser can read. Emoji and accented characters live in the allowed ranges and pass
     * through untouched — iteration is by code point so surrogate pairs are never split.
     */
    static String safeText(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder cleaned = new StringBuilder(raw.length());
        raw.codePoints().forEach(cp -> {
            if (cp == 0x9 || cp == 0xA || cp == 0xD
                    || (cp >= 0x20 && cp <= 0xD7FF)
                    || (cp >= 0xE000 && cp <= 0xFFFD)
                    || (cp >= 0x10000 && cp <= 0x10FFFF)) {
                cleaned.appendCodePoint(cp);
            }
        });
        return cleaned.toString();
    }

    private static boolean isPresent(String value) {
        return value != null && !value.isBlank();
    }

    private String companyNameOrNull() {
        var settings = globalSettingsService.getSettingsDto();
        if (settings == null || !isPresent(settings.getCompanyName())) {
            return null;
        }
        return settings.getCompanyName();
    }

    /** Host portion of the configured origin — derived, never invented. */
    private static String hostOf(String origin) {
        try {
            String host = java.net.URI.create(origin).getHost();
            return host != null ? host : origin;
        } catch (IllegalArgumentException ex) {
            return origin;
        }
    }
}
