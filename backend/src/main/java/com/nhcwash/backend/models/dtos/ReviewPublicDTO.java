package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** Public review card — never exposes email or full identity. */
@Data
@Schema(description = "Avis public (mur d'avis).")
public class ReviewPublicDTO {
    private Long id;
    @Schema(example = "5")
    private int rating;
    private String comment;
    /** First name + last-name initial, e.g. "Marie D." */
    @Schema(example = "Marie D.")
    private String displayName;
    private String createdAt;
    /** True when the author edited the review (drives the "modifié" indicator). */
    private boolean edited;
    /** Always true — every reviewer is a verified client by construction. */
    private boolean verified;
}
