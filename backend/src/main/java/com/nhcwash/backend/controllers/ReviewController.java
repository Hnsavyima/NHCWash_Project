package com.nhcwash.backend.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.MyReviewDTO;
import com.nhcwash.backend.models.dtos.ReviewRequest;
import com.nhcwash.backend.models.dtos.ReviewTranslationDTO;
import com.nhcwash.backend.models.dtos.ReviewWallDTO;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.ReviewService;
import com.nhcwash.backend.services.ReviewTranslationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/reviews")
@Tag(name = "Avis clients", description = "Mur d'avis public + gestion de l'avis du client authentifié.")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;
    private final ReviewTranslationService reviewTranslationService;
    private final UserRepository userRepository;

    @GetMapping
    @Operation(summary = "Mur d'avis public (publiés, paginé) + résumé")
    public ResponseEntity<ReviewWallDTO> listPublic(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size) {
        return ResponseEntity.ok(reviewService.listPublished(page, size));
    }

    /**
     * Public, unauthenticated: the review wall is readable logged-out, so translating what it shows must be
     * too. POST rather than GET because the first call for a given (review, language) has a side effect —
     * it fills the server-side cache and spends provider quota.
     */
    @PostMapping("/{id}/translate")
    @Operation(summary = "Traduire un avis publié dans une des langues du site (public, mis en cache)")
    public ResponseEntity<ReviewTranslationDTO> translate(
            @PathVariable("id") Long id,
            @RequestParam("lang") String lang) {
        return ResponseEntity.ok(reviewTranslationService.translate(id, lang));
    }

    @GetMapping("/me")
    @Operation(summary = "Mon avis (+ éligibilité)")
    public ResponseEntity<MyReviewDTO> myReview() {
        return withClient(userId -> ResponseEntity.ok(reviewService.getMyReview(userId)));
    }

    @PostMapping
    @Operation(summary = "Publier mon avis (client avec commande livrée)")
    public ResponseEntity<MyReviewDTO> create(@Valid @RequestBody ReviewRequest request) {
        return withClient(userId -> ResponseEntity.ok(reviewService.createReview(userId, request)));
    }

    @PutMapping("/me")
    @Operation(summary = "Modifier mon avis")
    public ResponseEntity<MyReviewDTO> update(@Valid @RequestBody ReviewRequest request) {
        return withClient(userId -> ResponseEntity.ok(reviewService.updateMyReview(userId, request)));
    }

    @DeleteMapping("/me")
    @Operation(summary = "Supprimer mon avis (RGPD, suppression réelle)")
    public ResponseEntity<Void> delete() {
        return withClient(userId -> {
            reviewService.deleteMyReview(userId);
            return ResponseEntity.noContent().build();
        });
    }

    /** Resolves the authenticated client's id and runs the action, or 401/404. */
    private <T> ResponseEntity<T> withClient(java.util.function.Function<Long, ResponseEntity<T>> action) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return userRepository.findByEmail(authentication.getName())
                .map(user -> action.apply(user.getUserId()))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }
}
