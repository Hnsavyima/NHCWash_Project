package com.nhcwash.backend.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.ReviewRequest;
import com.nhcwash.backend.models.entities.Review;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.ReviewStatus;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.ReviewRepository;
import com.nhcwash.backend.repositories.UserRepository;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock private ReviewRepository reviewRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private UserRepository userRepository;
    @Mock private DtoConverter dtoConverter;

    @InjectMocks private ReviewService reviewService;

    private static final long USER_ID = 3L;

    private ReviewRequest request(int rating, String comment) {
        ReviewRequest r = new ReviewRequest();
        r.setRating(rating);
        r.setComment(comment);
        return r;
    }

    private void delivered(boolean has) {
        lenient().when(orderRepository.existsByClient_UserIdAndStatus(USER_ID, OrderStatus.DELIVERED)).thenReturn(has);
    }

    @Test
    void createWithoutDeliveredOrderIs403() {
        delivered(false);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> reviewService.createReview(USER_ID, request(5, "Super")));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void secondReviewIs409() {
        delivered(true);
        when(reviewRepository.existsByUser_UserId(USER_ID)).thenReturn(true);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> reviewService.createReview(USER_ID, request(4, null)));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void firstReviewIsSavedPublished() {
        delivered(true);
        when(reviewRepository.existsByUser_UserId(USER_ID)).thenReturn(false);
        User user = new User();
        user.setUserId(USER_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        lenient().when(reviewRepository.findByUser_UserId(USER_ID)).thenReturn(Optional.empty());

        reviewService.createReview(USER_ID, request(5, "  Excellent  "));

        ArgumentCaptor<Review> captor = ArgumentCaptor.forClass(Review.class);
        verify(reviewRepository).save(captor.capture());
        Review saved = captor.getValue();
        assertEquals(ReviewStatus.PUBLISHED, saved.getStatus());
        assertEquals(5, saved.getRating());
        assertEquals("Excellent", saved.getComment(), "comment trimmed");
        assertEquals(false, saved.isEdited());
    }

    @Test
    void authorDeleteHardDeletesRow() {
        Review existing = new Review();
        when(reviewRepository.findByUser_UserId(USER_ID)).thenReturn(Optional.of(existing));
        reviewService.deleteMyReview(USER_ID);
        verify(reviewRepository, times(1)).delete(existing);
    }

    @Test
    void hideSetsHiddenStatusAndReason() {
        Review r = new Review();
        r.setStatus(ReviewStatus.PUBLISHED);
        when(reviewRepository.findById(9L)).thenReturn(Optional.of(r));
        reviewService.hide(9L, "spam");
        assertEquals(ReviewStatus.HIDDEN, r.getStatus());
        assertEquals("spam", r.getHiddenReason());
    }

    @Test
    void publicListCapsPageSizeAt50() {
        Page<Review> empty = new PageImpl<>(java.util.List.of());
        when(reviewRepository.findByStatusOrderByCreatedAtDesc(eq(ReviewStatus.PUBLISHED), any(Pageable.class)))
                .thenReturn(empty);
        lenient().when(reviewRepository.countByStatus(ReviewStatus.PUBLISHED)).thenReturn(0L);
        lenient().when(reviewRepository.averageRatingByStatus(ReviewStatus.PUBLISHED)).thenReturn(null);

        reviewService.listPublished(0, 9999);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(reviewRepository).findByStatusOrderByCreatedAtDesc(eq(ReviewStatus.PUBLISHED), captor.capture());
        assertEquals(50, captor.getValue().getPageSize(), "page size capped at 50");
    }
}
