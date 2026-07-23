package com.nhcwash.backend.models.entities;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Singleton row ({@code id = 1}) for site-wide company & contact information.
 */
@Entity
@Table(name = "global_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GlobalSettings {

    public static final long SINGLETON_ID = 1L;

    @Id
    @Column(name = "id", nullable = false)
    private Long id = SINGLETON_ID;

    @Column(name = "company_name", nullable = false, length = 200)
    private String companyName;

    @Column(name = "contact_email", nullable = false, length = 255)
    private String contactEmail;

    @Column(name = "contact_phone", nullable = false, length = 80)
    private String contactPhone;

    @Column(name = "address", nullable = false, length = 1000)
    private String address;

    @Column(name = "vat_number", nullable = false, length = 120)
    private String vatNumber;

    @Column(name = "opening_hours_description", nullable = false, columnDefinition = "TEXT")
    private String openingHoursDescription;

    @Column(name = "support_email", nullable = false, length = 255)
    private String supportEmail;

    /** Active la génération automatique quotidienne des créneaux (cf. TimeSlotAutoGenerationService). */
    @Column(name = "auto_generation_enabled", nullable = false)
    private Boolean autoGenerationEnabled = Boolean.TRUE;

    /** Nombre de jours à l'avance pour lesquels les créneaux sont générés automatiquement. */
    @Column(name = "slot_generation_horizon_days", nullable = false)
    private Integer slotGenerationHorizonDays = 14;

    /** Montant minimum de commande (articles hors livraison). {@code null} = règle désactivée. */
    @Column(name = "minimum_order_amount", precision = 10, scale = 2)
    private BigDecimal minimumOrderAmount;

    /** Frais de livraison appliqués sous le seuil de gratuité. {@code null} = pas de frais. */
    @Column(name = "delivery_fee", precision = 10, scale = 2)
    private BigDecimal deliveryFee;

    /** Seuil de sous-total à partir duquel la livraison est gratuite. {@code null} = règle désactivée (frais toujours appliqués). */
    @Column(name = "free_delivery_threshold", precision = 10, scale = 2)
    private BigDecimal freeDeliveryThreshold;
}
