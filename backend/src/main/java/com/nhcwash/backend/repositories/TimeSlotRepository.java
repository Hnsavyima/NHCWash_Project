package com.nhcwash.backend.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;

import com.nhcwash.backend.models.entities.TimeSlot;
import com.nhcwash.backend.models.enumerations.SlotType;

public interface TimeSlotRepository extends JpaRepository<TimeSlot, Long> {

    List<TimeSlot> findAllByOrderByStartAtAsc();

    List<TimeSlot> findByIsActiveTrueOrderByStartAtAsc();

    List<TimeSlot> findByIsActiveTrueAndSlotTypeOrderByStartAtAsc(SlotType slotType);

    /** Garde-fou d'idempotence pour la génération automatique : évite les doublons (même type + même début). */
    boolean existsBySlotTypeAndStartAt(SlotType slotType, LocalDateTime startAt);
}
