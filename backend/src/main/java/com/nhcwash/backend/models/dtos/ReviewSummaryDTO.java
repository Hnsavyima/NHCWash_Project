package com.nhcwash.backend.models.dtos;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Aggregate over published reviews. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReviewSummaryDTO {
    /** Mean rating rounded to one decimal (0 when no reviews). */
    private double average;
    private long count;
}
