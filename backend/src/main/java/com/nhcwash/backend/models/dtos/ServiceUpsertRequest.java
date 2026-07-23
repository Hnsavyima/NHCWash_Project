package com.nhcwash.backend.models.dtos;

import java.math.BigDecimal;
import java.util.Map;

import com.nhcwash.backend.models.enumerations.PricingUnit;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ServiceUpsertRequest {

    @NotBlank
    @Size(max = 120)
    private String name;

    private String description;

    @NotNull
    @DecimalMin(value = "0.0", inclusive = true)
    private BigDecimal basePrice;

    @NotNull
    private Long categoryId;

    @Min(0)
    private Integer estimatedDelayHours;

    private Boolean active;

    /** Billing unit. Required from the admin API. */
    @NotNull
    private PricingUnit pricingUnit;

    /** Minimum orderable quantity; null = no minimum. */
    @Min(1)
    private Integer minQuantity;

    /** Optional per-language name overrides ({@code {"en":..,"nl":..,"de":..}}); French-only save is allowed. */
    private Map<String, String> nameTranslations;

    /** Optional per-language description overrides. */
    private Map<String, String> descriptionTranslations;
}
