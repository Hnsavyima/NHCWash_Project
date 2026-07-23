package com.nhcwash.backend.models.dtos;

import java.util.List;

import lombok.Data;

/** GET /api/reviews — a page of public reviews plus the overall summary. */
@Data
public class ReviewWallDTO {
    private List<ReviewPublicDTO> content;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private ReviewSummaryDTO summary;
}
