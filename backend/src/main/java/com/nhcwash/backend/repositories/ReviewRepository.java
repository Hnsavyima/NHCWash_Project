package com.nhcwash.backend.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nhcwash.backend.models.entities.Review;
import com.nhcwash.backend.models.enumerations.ReviewStatus;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    Optional<Review> findByUser_UserId(Long userId);

    boolean existsByUser_UserId(Long userId);

    /** Public wall: one status (PUBLISHED), newest first, paginated. */
    @EntityGraph(attributePaths = {"user"})
    Page<Review> findByStatusOrderByCreatedAtDesc(ReviewStatus status, Pageable pageable);

    long countByStatus(ReviewStatus status);

    /** Mean rating over a status; null when there are none. */
    @Query("SELECT AVG(r.rating) FROM Review r WHERE r.status = :status")
    Double averageRatingByStatus(@Param("status") ReviewStatus status);

    /** Admin list (all statuses), newest first. */
    @EntityGraph(attributePaths = {"user"})
    List<Review> findAllByOrderByCreatedAtDesc();

    /** Admin list filtered by status, newest first. */
    @EntityGraph(attributePaths = {"user"})
    List<Review> findByStatusOrderByCreatedAtDesc(ReviewStatus status);

    /** Backup export: all reviews with their author loaded. */
    @EntityGraph(attributePaths = {"user"})
    @Query("SELECT r FROM Review r ORDER BY r.reviewId")
    List<Review> findAllForExport();
}
