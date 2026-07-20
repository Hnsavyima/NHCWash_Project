package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nhcwash.backend.models.entities.TimeSlot;
import com.nhcwash.backend.models.enumerations.AppointmentStatus;
import com.nhcwash.backend.repositories.AppointmentRepository;

/**
 * The single source of truth for slot occupancy: what the listing endpoint shows (remainingCapacity)
 * and what the booking guard enforces (isFull) both derive from these two methods, over the exact same
 * non-cancelled-count query. If these are right, the picker and the 409 can never disagree.
 */
@ExtendWith(MockitoExtension.class)
class SlotCapacityServiceTest {

    @Mock private AppointmentRepository appointmentRepository;

    @InjectMocks private SlotCapacityService service;

    private static TimeSlot slot(long id, int capacityMax) {
        TimeSlot s = new TimeSlot();
        s.setSlotId(id);
        s.setCapacityMax(capacityMax);
        return s;
    }

    private void bookings(long slotId, long count) {
        when(appointmentRepository.countBySlot_SlotIdAndStatusNot(slotId, AppointmentStatus.CANCELLED)).thenReturn(count);
    }

    @Test
    void slotAtCapacity_isFull_withZeroRemaining() {
        TimeSlot s = slot(1L, 8);
        bookings(1L, 8);

        assertThat(service.isFull(s)).isTrue();
        assertThat(service.remainingCapacity(s)).isZero();
    }

    @Test
    void slotBelowCapacity_isNotFull_withRemainingReported() {
        TimeSlot s = slot(2L, 8);
        bookings(2L, 5);

        assertThat(service.isFull(s)).isFalse();
        assertThat(service.remainingCapacity(s)).isEqualTo(3);
    }

    @Test
    void overbookedSlot_isFull_andRemainingNeverGoesNegative() {
        TimeSlot s = slot(3L, 8);
        bookings(3L, 9);

        assertThat(service.isFull(s)).isTrue();
        assertThat(service.remainingCapacity(s)).isZero();
    }
}
