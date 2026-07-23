package com.nhcwash.backend.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.ReviewAdminDTO;
import com.nhcwash.backend.models.dtos.ReviewHideRequest;
import com.nhcwash.backend.models.enumerations.ReviewStatus;
import com.nhcwash.backend.services.ReviewService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/reviews")
@Tag(name = "Admin - Avis", description = "Modération des avis clients (masquer / réafficher).")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminReviewController {

    private final ReviewService reviewService;

    @GetMapping
    @Operation(summary = "Lister les avis (tous statuts, filtrable)")
    public ResponseEntity<List<ReviewAdminDTO>> list(
            @RequestParam(name = "status", required = false) String status) {
        return ResponseEntity.ok(reviewService.adminList(parseStatus(status)));
    }

    @PatchMapping("/{id}/hide")
    @Operation(summary = "Masquer un avis (avec motif optionnel)")
    public ResponseEntity<ReviewAdminDTO> hide(
            @PathVariable(name = "id") Long id,
            @Valid @RequestBody(required = false) ReviewHideRequest body) {
        String reason = body != null ? body.getReason() : null;
        return ResponseEntity.ok(reviewService.hide(id, reason));
    }

    @PatchMapping("/{id}/unhide")
    @Operation(summary = "Réafficher un avis")
    public ResponseEntity<ReviewAdminDTO> unhide(@PathVariable(name = "id") Long id) {
        return ResponseEntity.ok(reviewService.unhide(id));
    }

    private static ReviewStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ReviewStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Statut invalide : " + status);
        }
    }
}
