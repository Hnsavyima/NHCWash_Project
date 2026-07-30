package com.nhcwash.backend.models.entities;

import com.nhcwash.backend.models.enumerations.SlotType;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
// Index composite dans l'ordre « égalités d'abord, colonne de tri en dernier » : MySQL satisfait ainsi
// le WHERE et l'ORDER BY avec le même index, et supprime le filesort. Sert
// TimeSlotRepository#findByIsActiveTrueAndSlotTypeOrderByStartAtAsc — le sélecteur de créneaux, chemin chaud.
@Table(name = "time_slots", indexes = {
        @Index(name = "idx_time_slots_active_type_start", columnList = "is_active, slot_type, start_at")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TimeSlot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long slotId;

    @Enumerated(EnumType.STRING)
    @Column(name = "slot_type", nullable = false, length = 20)
    private SlotType slotType; // PICKUP | DELIVERY

    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    @Column(name = "end_at", nullable = false)
    private LocalDateTime endAt;

    @Column(name = "capacity_max", nullable = false)
    private Integer capacityMax;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @OneToMany(mappedBy = "slot", cascade = CascadeType.ALL)
    private List<Appointment> appointments = new ArrayList<>();
}
