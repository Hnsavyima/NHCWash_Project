package com.nhcwash.backend.models.dtos;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Facture associée à une commande (montants + lignes + lien PDF).")
public class InvoiceDTO {
    @Schema(description = "Identifiant de la facture.", example = "1")
    private Long id;
    @Schema(description = "Identifiant de la commande liée.", example = "18")
    private Long orderId;
    @Schema(description = "Numéro de facture.", example = "INV-2026-00018")
    private String invoiceNumber;
    @Schema(description = "Date d'émission.")
    private LocalDateTime issuedAt;
    @Schema(description = "Taux de TVA.", example = "0.21")
    private BigDecimal vatRate;
    @Schema(description = "Sous-total HT.", example = "24.38")
    private BigDecimal subtotal;
    @Schema(description = "Montant TVA.", example = "5.12")
    private BigDecimal vatAmount;
    @Schema(description = "Total TTC.", example = "29.50")
    private BigDecimal total;
    @Schema(description = "Chemin/URL du PDF si stocké.", example = "/invoices/INV-2026-00018.pdf")
    private String pdfPath;
    @Schema(description = "Lignes de facture.")
    private List<InvoiceLineDTO> lines;
}
