package com.nhcwash.backend.models.dtos;

import lombok.Data;

/** GET /api/reviews/me — the client's own review (null if none) plus whether they may post one. */
@Data
public class MyReviewDTO {
    /** The client's review, or null if they have not written one. */
    private ReviewOwnDTO review;
    /** True when the client has ≥ 1 delivered order (eligible to create/keep a review). */
    private boolean canReview;
}
