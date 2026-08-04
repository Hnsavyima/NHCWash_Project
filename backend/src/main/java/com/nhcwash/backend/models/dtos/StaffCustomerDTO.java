package com.nhcwash.backend.models.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * Annuaire client en LECTURE SEULE, destiné au personnel (réception et livraison).
 *
 * <p>DTO délibérément distinct de {@link AdminUserListDTO} : celui-ci expose le rôle, l'état actif,
 * l'archivage et le motif de suspension, qui sont des attributs d'administration. Ici, strictement les
 * quatre données nécessaires pour joindre un client au sujet d'une commande — plus l'identifiant, qui
 * sert de clé de ligne et de critère de recherche. Aucun champ ne doit être ajouté à ce DTO sans se
 * demander d'abord si un livreur a besoin de le voir.
 */
@Data
@Schema(description = "Fiche client en lecture seule pour le personnel (nom, email, téléphone, adresse).")
public class StaffCustomerDTO {

    @Schema(description = "Identifiant du compte (clé de ligne et critère de recherche).", example = "42")
    private Long id;

    @Schema(description = "Prénom.", example = "Nadia")
    private String firstName;

    @Schema(description = "Nom.", example = "Sav")
    private String lastName;

    @Schema(description = "Email de contact.", example = "nadia@example.com")
    private String email;

    @Schema(description = "Téléphone de contact.", example = "+32 470 12 34 56")
    private String phone;

    /** « rue numéro, code postal ville » ; null quand le client n'a enregistré aucune adresse. */
    @Schema(description = "Adresse postale par défaut, aplatie.", example = "Avenue Dailly 111, 1030 Schaerbeek")
    private String defaultAddressSummary;
}
