package com.nhcwash.backend.repositories;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nhcwash.backend.models.entities.ClosurePeriod;

public interface ClosurePeriodRepository extends JpaRepository<ClosurePeriod, Long> {

    List<ClosurePeriod> findAllByOrderByStartDateAsc();

    /**
     * Périodes de fermeture couvrant une date donnée : appeler avec {@code (date, date)}.
     * Une période couvre la date lorsque {@code startDate <= date <= endDate}.
     */
    List<ClosurePeriod> findByStartDateLessThanEqualAndEndDateGreaterThanEqual(LocalDate startBound, LocalDate endBound);
}
