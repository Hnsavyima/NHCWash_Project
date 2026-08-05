package com.nhcwash.backend.services;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.ReviewTranslationDTO;
import com.nhcwash.backend.models.entities.Review;
import com.nhcwash.backend.models.entities.ReviewTranslation;
import com.nhcwash.backend.models.enumerations.ReviewStatus;
import com.nhcwash.backend.repositories.ReviewRepository;
import com.nhcwash.backend.repositories.ReviewTranslationRepository;
import com.nhcwash.backend.util.AuditLog;
import com.nhcwash.backend.util.Messages;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * On-demand translation of published review comments, cached server-side so each review is sent to the
 * provider once per interface language.
 *
 * <p><b>Deliberately not {@code @Transactional} at method level.</b> The DeepL call can take up to ten
 * seconds; holding a database connection across it would tie pool capacity to a third party's latency. The
 * repository calls each run in their own short transaction instead, with the network call sitting between
 * them and outside any of them.
 *
 * <p>Only {@link ReviewStatus#PUBLISHED} reviews are translatable. A hidden review answers 404, exactly as
 * an unknown id does: a moderator's decision to hide must not be observable — let alone reversible —
 * through this endpoint.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReviewTranslationService {

    private final ReviewRepository reviewRepository;
    private final ReviewTranslationRepository translationRepository;
    private final DeepLTranslationService deepL;

    /**
     * Returns the review's comment in {@code uiLanguage}, from cache when possible and from DeepL otherwise.
     *
     * @param reviewId   public review id
     * @param uiLanguage the visitor's interface language (fr, en, nl, de)
     */
    public ReviewTranslationDTO translate(Long reviewId, String uiLanguage) {
        String target = DeepLTranslationService.toDeepLTarget(uiLanguage);
        if (target == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    Messages.get("error.translation.unsupportedLanguage"));
        }
        String lang = normaliseSiteLanguage(uiLanguage);

        Review review = reviewRepository.findById(reviewId)
                .filter(r -> r.getStatus() == ReviewStatus.PUBLISHED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, Messages.get("error.review.notFound")));

        String comment = review.getComment();
        if (comment == null || comment.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, Messages.get("error.translation.noComment"));
        }
        String hash = sha256(comment);

        Optional<ReviewTranslation> cached = translationRepository
                .findByReview_ReviewIdAndTargetLang(reviewId, lang);
        if (cached.isPresent() && hash.equals(cached.get().getSourceHash())) {
            return toDto(reviewId, lang, cached.get());
        }

        // Cache miss, or the comment changed since it was cached. Network call happens here, outside any
        // transaction and outside any lock.
        DeepLTranslationService.Result result = deepL.translate(comment, target);

        ReviewTranslation row = cached.orElseGet(ReviewTranslation::new);
        row.setReview(review);
        row.setTargetLang(lang);
        row.setTranslatedText(result.translatedText());
        row.setDetectedSourceLang(result.detectedSourceLang());
        row.setSourceHash(hash);
        row.setCreatedAt(LocalDateTime.now());
        try {
            translationRepository.save(row);
        } catch (DataIntegrityViolationException e) {
            // Two visitors asked for the same review in the same language at the same time; the unique
            // constraint let exactly one row through. Serve the winner rather than failing the loser.
            log.debug("Concurrent translation insert for review {} lang {} — re-reading", reviewId, lang);
            return translationRepository.findByReview_ReviewIdAndTargetLang(reviewId, lang)
                    .map(existing -> toDto(reviewId, lang, existing))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                            Messages.get("error.translation.providerUnavailable")));
        }
        AuditLog.info("AUDIT review-translated reviewId={} lang={} detected={}",
                reviewId, lang, result.detectedSourceLang());
        return toDto(reviewId, lang, row);
    }

    /**
     * Drops every cached translation of a review. Called when the author edits their review: the content
     * hash already prevents a stale row from being served, this simply stops dead rows accumulating and
     * stops us holding a translation of text the author has replaced.
     */
    public int evict(Long reviewId) {
        return translationRepository.deleteByReviewId(reviewId);
    }

    private static ReviewTranslationDTO toDto(Long reviewId, String lang, ReviewTranslation row) {
        return new ReviewTranslationDTO(reviewId, lang, row.getTranslatedText(),
                row.getDetectedSourceLang(), true);
    }

    /** "en-GB" / "EN" / "en_US" all denote the site language "en". */
    private static String normaliseSiteLanguage(String uiLanguage) {
        String base = uiLanguage.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        int dash = base.indexOf('-');
        return dash > 0 ? base.substring(0, dash) : base;
    }

    /** Lowercase hex SHA-256 of the exact comment sent for translation. */
    static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is mandated by the JDK; unreachable in practice.
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
