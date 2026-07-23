package com.nhcwash.backend.models.entities;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "invoice_lines")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long invoiceLineId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @Column(nullable = false, length = 160)
    private String label;

    @Column(nullable = false)
    private Integer quantity;

    /** Billing unit snapshot (PER_KG/PER_ITEM/FLAT) for the invoice unit-label column; null for legacy lines. */
    @Column(name = "pricing_unit", length = 20)
    private String pricingUnit;

    /** System-service code snapshot (e.g. DELIVERY_FEE); non-null ⇒ the line renders as a system/fee row. */
    @Column(name = "system_code", length = 40)
    private String systemCode;

    @Column(name = "unit_price", precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "line_total", precision = 10, scale = 2)
    private BigDecimal lineTotal;
}
