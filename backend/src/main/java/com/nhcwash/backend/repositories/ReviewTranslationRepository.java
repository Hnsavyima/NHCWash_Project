package com.nhcwash.backend.repositories;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nhcwash.backend.models.entities.ReviewTranslation;

public interface ReviewTranslationRepository extends JpaRepository<ReviewTranslation, Long> {

    /** Cache lookup for one review in one interface language. */
    Optional<ReviewTranslation> findByReview_ReviewIdAndTargetLang(Long reviewId, String targetLang);

    /**
     * Housekeeping: drops every cached translation of a review. Called when the author edits their review
     * so the dead rows go away immediately, and defensively after a backup import. Correctness does not
     * depend on it — {@code sourceHash} already prevents a stale row from ever being served — and review
     * deletion is handled by the database's own {@code ON DELETE CASCADE}, not by this method.
     */
    @Modifying
    @Query("DELETE FROM ReviewTranslation t WHERE t.review.reviewId = :reviewId")
    int deleteByReviewId(@Param("reviewId") Long reviewId);
}
