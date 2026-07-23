package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Requête de création/mise à jour d'une adresse de livraison.")
public class UserAddressRequestDTO {

    @Size(max = 50)
    @Schema(description = "Libellé de l'adresse (optionnel).", example = "Domicile")
    private String label;

    @NotBlank
    @Size(max = 120)
    @Schema(description = "Rue.", example = "Rue de la Loi")
    private String street;

    @Size(max = 20)
    @Schema(description = "Numéro (optionnel).", example = "16")
    private String number;

    @Size(max = 20)
    @Schema(description = "Boîte/appartement (optionnel).", example = "B2")
    private String box;

    @Size(max = 20)
    @Schema(description = "Code postal (optionnel).", example = "1000")
    private String postalCode;

    @NotBlank
    @Size(max = 80)
    @Schema(description = "Ville.", example = "Bruxelles")
    private String city;

    @NotBlank
    @Size(max = 80)
    @Schema(description = "Pays.", example = "Belgique")
    private String country;

    @Schema(description = "Définit l'adresse comme adresse par défaut (optionnel).", example = "true")
    private Boolean defaultAddress;
}
