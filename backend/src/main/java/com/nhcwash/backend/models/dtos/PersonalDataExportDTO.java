package com.nhcwash.backend.models.dtos;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * GDPR right-of-access / portability payload: all personal data held about the authenticated user,
 * assembled for a self-service export (N5).
 */
@Data
@Schema(description = "Export RGPD des données personnelles du client authentifié.")
public class PersonalDataExportDTO {

    @Schema(description = "Version de schéma de l'export.", example = "nhcwash-personal-data-v1")
    private String schema = "nhcwash-personal-data-v1";

    @Schema(description = "Date/heure de génération de l'export (ISO-8601).", example = "2026-07-07T15:30:00")
    private String exportedAt;

    @Schema(description = "Profil du compte.")
    private UserDTO profile;

    @Schema(description = "Adresses enregistrées.")
    private List<UserAddressDTO> addresses;

    @Schema(description = "Commandes (avec lignes et historique de statut).")
    private List<OrderDTO> orders;

    @Schema(description = "Rendez-vous de collecte/livraison.")
    private List<AppointmentDTO> appointments;

    @Schema(description = "Factures.")
    private List<InvoiceDTO> invoices;
}
