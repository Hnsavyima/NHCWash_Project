package com.nhcwash.backend.models.entities;

import java.time.LocalDateTime;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Server-side cache of one machine translation of a {@link Review} comment into one interface language.
 * Filled on demand (a visitor pressing "Translate"), never at write time: nothing leaves the server until
 * somebody actually asks for it.
 *
 * <p><b>This is a cache, not a record.</b> Two consequences are deliberate:
 * <ul>
 *   <li>The row is keyed by {@code (review_id, target_lang)} and carries {@link #sourceHash}, the SHA-256 of
 *       the exact comment that was sent for translation. A cached row is served only when that hash still
 *       matches the review's current comment, so an edited review can never be served a stale translation —
 *       even if some other write path changes the comment without going through
 *       {@code ReviewService.updateMyReview}.</li>
 *   <li>The foreign key is declared {@code ON DELETE CASCADE} <b>at the database level</b>
 *       ({@link OnDelete}), not merely in application code. Review deletion is a real hard delete (RGPD,
 *       {@code ReviewService.deleteMyReview}); a client who erases their review must not leave their words
 *       behind in a cache table, and that guarantee must not depend on any particular code path being taken.</li>
 * </ul>
 *
 * <p>Not exported by {@code BackupExportService}: the content is regenerable from the review at any time,
 * and a backup should not carry copies of text a client may since have erased.
 */
@Entity
@Table(
        name = "review_translations",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_review_translation_lang",
                columnNames = {"review_id", "target_lang"}))
@Getter
@Setter
@NoArgsConstructor
public class ReviewTranslation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long translationId;

    /**
     * Owning review. {@code @OnDelete} makes Hibernate emit {@code ON DELETE CASCADE} on the generated
     * foreign key, so the database itself removes translations when a review row disappears.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "review_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Review review;

    /** Interface language this row translates into: one of the four the site serves (fr, en, nl, de). */
    @Column(name = "target_lang", nullable = false, length = 5)
    private String targetLang;

    /** The translated comment as returned by the provider. */
    @Column(name = "translated_text", columnDefinition = "TEXT")
    private String translatedText;

    /**
     * Source language reported by the provider's own detection, e.g. {@code FR}. The project never records
     * the language a review was written in, so this is the only place it becomes known — persisted on the
     * first translation rather than backfilled.
     */
    @Column(name = "detected_source_lang", length = 10)
    private String detectedSourceLang;

    /** SHA-256 (lowercase hex) of the comment that was translated. Guards against serving a stale cache. */
    @Column(name = "source_hash", nullable = false, length = 64)
    private String sourceHash;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
