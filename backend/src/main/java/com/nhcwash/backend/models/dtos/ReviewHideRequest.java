package com.nhcwash.backend.models.dtos;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** Admin hide payload — optional moderation reason. */
@Data
public class ReviewHideRequest {

    @Size(max = 500)
    private String reason;
}
