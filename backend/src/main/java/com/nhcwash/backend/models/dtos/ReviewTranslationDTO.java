package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * POST /api/reviews/{id}/translate — one machine translation of a published review's comment.
 *
 * <p>Carries {@code machineTranslated} explicitly rather than letting the caller assume it: the frontend is
 * required to label the text as machine-produced and to offer the original back, so the flag travels with
 * the payload instead of being implied by the endpoint that returned it.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Traduction automatique d'un avis public.")
public class ReviewTranslationDTO {

    private Long reviewId;

    /** Site interface language the text was translated into (fr, en, nl, de). */
    @Schema(example = "en")
    private String lang;

    private String translatedText;

    /** Language DeepL detected on the original, e.g. {@code FR}; null if it reported none. */
    @Schema(example = "FR")
    private String detectedSourceLang;

    /** Always true. The frontend must display this as a machine translation, never as the author's words. */
    private boolean machineTranslated;
}
