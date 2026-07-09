package com.nhcwash.backend.repositories;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nhcwash.backend.models.entities.RecurringSlotTemplate;
import com.nhcwash.backend.models.enumerations.SlotType;

public interface RecurringSlotTemplateRepository extends JpaRepository<RecurringSlotTemplate, Long> {

    List<RecurringSlotTemplate> findByIsActiveTrue();

    List<RecurringSlotTemplate> findAllByOrderByDayOfWeekAscStartTimeAsc();

    /** Garde-fou d'idempotence pour le seeding de la semaine type. */
    boolean existsByDayOfWeekAndSlotTypeAndStartTime(DayOfWeek dayOfWeek, SlotType slotType, LocalTime startTime);
}
