package com.nhcwash.backend.models.entities;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Période de fermeture (congés, jours fériés) durant laquelle aucune génération automatique
 * de créneaux n'est effectuée. Une date {@code d} est fermée lorsque
 * {@code startDate <= d <= endDate}.
 */
@Entity
@Table(name = "closure_periods")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ClosurePeriod {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long closureId;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "reason", length = 255)
    private String reason;
}
