package com.nhcwash.backend.models.dtos;

import lombok.Data;

/** The authenticated client's own review. */
@Data
public class ReviewOwnDTO {
    private Long id;
    private int rating;
    private String comment;
    private String status;
    private boolean edited;
    private String createdAt;
    private String updatedAt;
}
