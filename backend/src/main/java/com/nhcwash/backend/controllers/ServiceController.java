package com.nhcwash.backend.controllers;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.ServiceDTO;
import com.nhcwash.backend.repositories.ServiceRepository;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/services")
@Tag(
        name = "Services publics",
        description = "Catalogue public des prestations actives (Open Data / données publiques)."
)
@RequiredArgsConstructor
public class ServiceController {

    private final ServiceRepository serviceRepository;
    private final DtoConverter converter;

    @GetMapping
    @Operation(
            summary = "Lister les services actifs (public)",
            description = """
                    Retourne le catalogue public des services/prestations actifs de la blanchisserie.

                    Cet endpoint est public (sans JWT) et peut être consommé par le site vitrine
                    ou une application externe. Le paramètre 'lang' permet de demander les libellés
                    dans une langue donnée si des traductions existent.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Catalogue des services retourné avec succès")
    })
    public List<ServiceDTO> getAll(
            @Parameter(
                    description = "Code de langue utilisé pour traduire le contenu retourné (si disponible).",
                    example = "fr"
            )
            @RequestParam(name = "lang", defaultValue = "fr") String lang
    ) {
        return serviceRepository.findAll().stream()
                .filter(s -> !s.isHiddenSystemService())
                .filter(s -> Boolean.TRUE.equals(s.getIsActive()))
                .map(s -> converter.toServiceDto(s, lang))
                .collect(Collectors.toList());
    }
}
