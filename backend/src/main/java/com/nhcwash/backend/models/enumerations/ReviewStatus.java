package com.nhcwash.backend.models.enumerations;

/**
 * Publication state of a customer review.
 * <ul>
 *   <li>{@code PUBLISHED} — visible on the public wall (the default at creation, no pre-moderation);</li>
 *   <li>{@code HIDDEN} — admin soft-moderation: hidden from the public, still visible to admins.</li>
 * </ul>
 */
public enum ReviewStatus {
    PUBLISHED,
    HIDDEN
}
