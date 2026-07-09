package com.nhcwash.backend.models.entities;

import java.time.DayOfWeek;
import java.time.LocalTime;

import com.nhcwash.backend.models.enumerations.SlotType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Règle récurrente hebdomadaire servant de modèle à la génération automatique des créneaux.
 * Chaque règle active produit un {@link TimeSlot} par jour correspondant à {@code dayOfWeek}
 * sur l'horizon de génération.
 */
@Entity
@Table(name = "recurring_slot_templates")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecurringSlotTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long templateId;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false, length = 20)
    private DayOfWeek dayOfWeek; // MONDAY .. SUNDAY

    @Enumerated(EnumType.STRING)
    @Column(name = "slot_type", nullable = false, length = 20)
    private SlotType slotType; // PICKUP | DELIVERY

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "capacity_max", nullable = false)
    private Integer capacityMax;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;
}
