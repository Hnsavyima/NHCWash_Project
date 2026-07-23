package com.nhcwash.backend.models.entities;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nhcwash.backend.models.enumerations.PricingUnit;

@Entity
@Table(name = "services")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Service {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long serviceId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private ServiceCategory category;

    /** Base (source) name — French. */
    @Column(nullable = false, length = 120)
    private String name;

    /** Base (source) description — French. */
    @Column(columnDefinition = "TEXT")
    private String description;

    /** Per-language name overrides, e.g. {@code {"en":"..","nl":"..","de":".."}}. French stays in {@link #name}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "name_translations", columnDefinition = "json")
    private Map<String, String> nameTranslations;

    /** Per-language description overrides. French stays in {@link #description}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "description_translations", columnDefinition = "json")
    private Map<String, String> descriptionTranslations;

    @Column(name = "base_price", precision = 10, scale = 2)
    private BigDecimal basePrice;

    /** Mode de facturation : au kilo, à la pièce ou forfaitaire. Jamais nul (défaut {@code PER_ITEM}). */
    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_unit", nullable = false, length = 20)
    private PricingUnit pricingUnit = PricingUnit.PER_ITEM;

    /** Quantité minimale commandable (ex. 6 kg). {@code null} = pas de minimum. */
    @Column(name = "min_quantity")
    private Integer minQuantity;

    /**
     * Code interne marquant un service système (ex. {@code DELIVERY_FEE}). Non nul ⇒ le service est
     * masqué du catalogue public et n'est pas commandable directement par le client.
     * Non modifiable via l'API d'administration.
     */
    @Column(name = "system_code", unique = true)
    private String systemCode;

    @Column(name = "estimated_delay_hours")
    private Integer estimatedDelayHours;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @OneToMany(mappedBy = "service")
    private List<OrderItem> orderItems = new ArrayList<>();

    /**
     * System codes that mark a HIDDEN, non-purchasable internal service (never listed publicly, never
     * orderable, never editable via the catalogue admin API). Only the delivery-fee line qualifies —
     * services like Express carry a systemCode purely as a stable identifier and remain normal products.
     */
    private static final java.util.Set<String> HIDDEN_SYSTEM_CODES = java.util.Set.of("DELIVERY_FEE");

    /** True only for hidden internal services (e.g. DELIVERY_FEE); Express and other coded products are false. */
    public boolean isHiddenSystemService() {
        return systemCode != null && HIDDEN_SYSTEM_CODES.contains(systemCode);
    }
}
