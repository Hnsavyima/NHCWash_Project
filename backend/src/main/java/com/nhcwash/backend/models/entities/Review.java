package com.nhcwash.backend.models.entities;

import java.time.LocalDateTime;

import com.nhcwash.backend.models.enumerations.ReviewStatus;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A global (about-the-shop) customer review. One per client (unique FK). Editable by its author; an
 * admin can soft-hide it (never hard-delete). The author may hard-delete their own (RGPD).
 */
@Entity
// La contrainte d'unicité existante (un avis par utilisateur) est conservée telle quelle ; on ajoute
// seulement l'index servant findByStatusOrderByCreatedAtDesc — la seule requête paginée du projet.
@Table(
        name = "reviews",
        uniqueConstraints = @UniqueConstraint(name = "uk_review_user", columnNames = "user_id"),
        indexes = @Index(name = "idx_reviews_status_created", columnList = "status, created_at"))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long reviewId;

    /** One review per client (unique). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    /** 1–5, required. */
    @Column(nullable = false)
    private Integer rating;

    /** Optional free-text (≤ 1000 chars). */
    @Column(columnDefinition = "TEXT")
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReviewStatus status = ReviewStatus.PUBLISHED;

    /** Set true only when the author edits the review — drives the public "modifié" indicator (admin hide never sets it). */
    @Column(nullable = false)
    private boolean edited = false;

    /** Optional admin note when hidden; cleared on unhide. */
    @Column(name = "hidden_reason", length = 500)
    private String hiddenReason;

    /** When the review was hidden (null when published). */
    @Column(name = "hidden_at")
    private LocalDateTime hiddenAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
