package com.nhcwash.backend.services;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.MyReviewDTO;
import com.nhcwash.backend.models.dtos.ReviewAdminDTO;
import com.nhcwash.backend.models.dtos.ReviewPublicDTO;
import com.nhcwash.backend.models.dtos.ReviewRequest;
import com.nhcwash.backend.models.dtos.ReviewSummaryDTO;
import com.nhcwash.backend.models.dtos.ReviewWallDTO;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.entities.Review;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.ReviewStatus;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.ReviewRepository;
import com.nhcwash.backend.repositories.ReviewTranslationRepository;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.util.AuditLog;
import com.nhcwash.backend.util.Messages;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReviewService {

    static final int MAX_PAGE_SIZE = 50;
    static final int DEFAULT_PAGE_SIZE = 10;

    private final ReviewRepository reviewRepository;
    private final ReviewTranslationRepository reviewTranslationRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final DtoConverter dtoConverter;

    /** Eligibility is checked at post time: "has EVER had a delivered order". Later cancellations don't matter. */
    private boolean hasDeliveredOrder(Long userId) {
        return orderRepository.existsByClient_UserIdAndStatus(userId, OrderStatus.DELIVERED);
    }

    // ---- Public wall ----

    @Transactional(readOnly = true)
    public ReviewWallDTO listPublished(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size)); // cap so the public endpoint can't fetch everything
        Pageable pageable = PageRequest.of(safePage, safeSize);
        Page<Review> result = reviewRepository.findByStatusOrderByCreatedAtDesc(ReviewStatus.PUBLISHED, pageable);

        ReviewWallDTO dto = new ReviewWallDTO();
        dto.setContent(result.getContent().stream().map(dtoConverter::toReviewPublicDto).collect(Collectors.toList()));
        dto.setPage(safePage);
        dto.setSize(safeSize);
        dto.setTotalElements(result.getTotalElements());
        dto.setTotalPages(result.getTotalPages());
        dto.setSummary(publishedSummary());
        return dto;
    }

    private ReviewSummaryDTO publishedSummary() {
        long count = reviewRepository.countByStatus(ReviewStatus.PUBLISHED);
        Double avg = reviewRepository.averageRatingByStatus(ReviewStatus.PUBLISHED);
        double average = avg == null ? 0.0 : Math.round(avg * 10.0) / 10.0;
        return new ReviewSummaryDTO(average, count);
    }

    // ---- Client (own) ----

    @Transactional(readOnly = true)
    public MyReviewDTO getMyReview(Long userId) {
        MyReviewDTO dto = new MyReviewDTO();
        dto.setReview(reviewRepository.findByUser_UserId(userId).map(dtoConverter::toReviewOwnDto).orElse(null));
        dto.setCanReview(hasDeliveredOrder(userId));
        return dto;
    }

    @Transactional
    public MyReviewDTO createReview(Long userId, ReviewRequest request) {
        if (!hasDeliveredOrder(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    Messages.get("error.review.needsDeliveredOrder"));
        }
        if (reviewRepository.existsByUser_UserId(userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, Messages.get("error.review.alreadyPublished"));
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));

        LocalDateTime now = LocalDateTime.now();
        Review review = new Review();
        review.setUser(user);
        review.setRating(request.getRating());
        review.setComment(cleanComment(request.getComment()));
        review.setStatus(ReviewStatus.PUBLISHED);
        review.setEdited(false);
        review.setCreatedAt(now);
        review.setUpdatedAt(now);
        reviewRepository.save(review);
        AuditLog.info("AUDIT review-created userId={} rating={}", userId, request.getRating());
        return getMyReview(userId);
    }

    @Transactional
    public MyReviewDTO updateMyReview(Long userId, ReviewRequest request) {
        Review review = reviewRepository.findByUser_UserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, Messages.get("error.review.nothingToEdit")));
        review.setRating(request.getRating());
        review.setComment(cleanComment(request.getComment()));
        review.setEdited(true);
        review.setUpdatedAt(LocalDateTime.now());
        reviewRepository.save(review);
        // Les traductions en cache portaient l'ancien texte : on les supprime tout de suite. La
        // correction ne DÉPEND pas de cet appel — ReviewTranslation.sourceHash empêche de toute façon
        // de servir une traduction périmée — c'est de l'entretien : on ne conserve pas une traduction
        // d'un texte que l'auteur vient de remplacer.
        reviewTranslationRepository.deleteByReviewId(review.getReviewId());
        return getMyReview(userId);
    }

    /** RGPD: the author hard-deletes their own review (real DB delete). No-op if none. */
    @Transactional
    public void deleteMyReview(Long userId) {
        reviewRepository.findByUser_UserId(userId).ifPresent(r -> {
            reviewRepository.delete(r);
            AuditLog.info("AUDIT review-deleted-by-author userId={}", userId);
        });
    }

    // ---- Admin moderation ----

    @Transactional(readOnly = true)
    public List<ReviewAdminDTO> adminList(ReviewStatus statusFilter) {
        List<Review> reviews = statusFilter == null
                ? reviewRepository.findAllByOrderByCreatedAtDesc()
                : reviewRepository.findByStatusOrderByCreatedAtDesc(statusFilter);
        return reviews.stream().map(dtoConverter::toReviewAdminDto).collect(Collectors.toList());
    }

    @Transactional
    public ReviewAdminDTO hide(Long reviewId, String reason) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Avis introuvable"));
        review.setStatus(ReviewStatus.HIDDEN);
        review.setHiddenReason(reason != null && !reason.isBlank() ? reason.trim() : null);
        review.setHiddenAt(LocalDateTime.now());
        reviewRepository.save(review);
        AuditLog.info("AUDIT review-hidden reviewId={}", reviewId);
        return dtoConverter.toReviewAdminDto(review);
    }

    @Transactional
    public ReviewAdminDTO unhide(Long reviewId) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Avis introuvable"));
        review.setStatus(ReviewStatus.PUBLISHED);
        review.setHiddenReason(null);
        review.setHiddenAt(null);
        reviewRepository.save(review);
        AuditLog.info("AUDIT review-unhidden reviewId={}", reviewId);
        return dtoConverter.toReviewAdminDto(review);
    }

    private static String cleanComment(String comment) {
        if (comment == null) {
            return null;
        }
        String trimmed = comment.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
