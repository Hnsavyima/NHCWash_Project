package com.nhcwash.backend.models.dtos;

import lombok.Data;

/** Admin moderation view — includes author identity and moderation fields. */
@Data
public class ReviewAdminDTO {
    private Long id;
    private int rating;
    private String comment;
    private String status;
    private String hiddenReason;
    private String hiddenAt;
    private String authorName;
    private String authorEmail;
    private boolean edited;
    private String createdAt;
    private String updatedAt;
}
