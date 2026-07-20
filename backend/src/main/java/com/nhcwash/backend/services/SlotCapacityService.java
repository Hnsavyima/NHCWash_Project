package com.nhcwash.backend.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nhcwash.backend.models.entities.TimeSlot;
import com.nhcwash.backend.models.enumerations.AppointmentStatus;
import com.nhcwash.backend.repositories.AppointmentRepository;

import lombok.RequiredArgsConstructor;

/**
 * Single source of truth for slot occupancy. Both the availability shown by the listing endpoint
 * ({@link TimeSlotService}) and the capacity guard that returns 409 at booking time
 * ({@link AppointmentService}) go through here, so the "is this slot full" decision can never drift
 * between what the picker displays and what the booking check enforces.
 */
@Service
@RequiredArgsConstructor
public class SlotCapacityService {

    private final AppointmentRepository appointmentRepository;

    /** Non-cancelled appointments currently held against this slot. */
    @Transactional(readOnly = true)
    public int bookedCount(Long slotId) {
        return (int) appointmentRepository.countBySlot_SlotIdAndStatusNot(slotId, AppointmentStatus.CANCELLED);
    }

    /** Places left before the slot is full (never negative). */
    @Transactional(readOnly = true)
    public int remainingCapacity(TimeSlot slot) {
        return Math.max(0, slot.getCapacityMax() - bookedCount(slot.getSlotId()));
    }

    /** True once bookings have reached {@link TimeSlot#getCapacityMax()} — the exact 409 condition. */
    @Transactional(readOnly = true)
    public boolean isFull(TimeSlot slot) {
        return bookedCount(slot.getSlotId()) >= slot.getCapacityMax();
    }
}
