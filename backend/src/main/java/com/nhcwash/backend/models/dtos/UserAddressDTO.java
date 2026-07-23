package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Adresse de livraison associée à un client.")
public class UserAddressDTO {
    @Schema(description = "Identifiant de l'adresse.", example = "1")
    private Long id;

    @Schema(description = "Libellé (optionnel).", example = "Domicile")
    private String label;

    @Schema(description = "Rue.", example = "Rue de la Loi")
    private String street;

    @Schema(description = "Numéro (optionnel).", example = "16")
    private String number;

    @Schema(description = "Boîte/appartement (optionnel).", example = "B2")
    private String box;

    @Schema(description = "Code postal (optionnel).", example = "1000")
    private String postalCode;

    @Schema(description = "Ville.", example = "Bruxelles")
    private String city;

    @Schema(description = "Pays.", example = "Belgique")
    private String country;

    @Schema(description = "Indique si l'adresse est celle par défaut.", example = "true")
    private Boolean defaultAddress;
}
