package com.nhcwash.backend.models.entities;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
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
// Sert findByStartDateLessThanEqualAndEndDateGreaterThanEqual — le test « ce jour est-il fermé ? »,
// évalué à chaque génération de créneaux et à chaque affichage du calendrier.
@Table(name = "closure_periods", indexes = {
        @Index(name = "idx_closure_periods_dates", columnList = "start_date, end_date")
})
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
