package com.nhcwash.backend.controllers;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.PaymentDTO;
import com.nhcwash.backend.repositories.PaymentRepository;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/payments")
@Tag(
        name = "Admin - Paiements",
        description = "Consultation des paiements côté administration."
)
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminPaymentController {

    private final PaymentRepository paymentRepository;
    private final DtoConverter dtoConverter;

    @GetMapping
    @Operation(
            summary = "Lister les paiements",
            description = "Retourne la liste des paiements (admin)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste retournée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié (JWT manquant ou invalide)"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (admin requis)")
    })
    public ResponseEntity<List<PaymentDTO>> listPayments() {
        List<PaymentDTO> body = paymentRepository.findAllWithOrderByCreatedAtDesc().stream()
                .map(dtoConverter::toPaymentDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(body);
    }
}
