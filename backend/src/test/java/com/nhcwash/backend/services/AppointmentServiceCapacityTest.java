package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.AppointmentBookingRequestDTO;
import com.nhcwash.backend.models.entities.Appointment;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.TimeSlot;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.entities.UserAddress;
import com.nhcwash.backend.models.enumerations.AppointmentType;
import com.nhcwash.backend.models.enumerations.SlotType;
import com.nhcwash.backend.repositories.AppointmentRepository;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.TimeSlotRepository;
import com.nhcwash.backend.repositories.UserAddressRepository;

/**
 * Safety-net + orphan-cleanup regression for the checkout booking path.
 *
 * - Booking a full slot still returns 409 (the race-condition guard survives).
 * - When that 409 fires, the order created earlier in the same checkout attempt is auto-cancelled
 *   (via {@link OrderService#cancelOrderAfterFailedBooking}).
 * - A normal (non-full) booking never triggers the cancellation.
 */
@ExtendWith(MockitoExtension.class)
class AppointmentServiceCapacityTest {

    @Mock private OrderRepository orderRepository;
    @Mock private UserAddressRepository userAddressRepository;
    @Mock private TimeSlotRepository timeSlotRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private SlotCapacityService slotCapacityService;
    @Mock private OrderService orderService;

    @InjectMocks private AppointmentService appointmentService;

    private Order ownedOrder(Long userId) {
        User client = new User();
        client.setUserId(userId);
        Order order = new Order();
        order.setOrderId(10L);
        order.setClient(client);
        return order;
    }

    private TimeSlot futurePickupSlot() {
        TimeSlot slot = new TimeSlot();
        slot.setSlotId(30L);
        slot.setIsActive(true);
        slot.setSlotType(SlotType.PICKUP);
        slot.setStartAt(LocalDateTime.now().plusDays(1));
        slot.setCapacityMax(8);
        return slot;
    }

    private AppointmentBookingRequestDTO pickupBooking() {
        AppointmentBookingRequestDTO dto = new AppointmentBookingRequestDTO();
        dto.setOrderId(10L);
        dto.setTimeSlotId(30L);
        dto.setAddressId(20L);
        dto.setType(AppointmentType.PICKUP);
        return dto;
    }

    @Test
    void bookingAFullSlot_returns409_andAutoCancelsTheOrder() {
        Long userId = 1L;
        when(orderRepository.findWithDetailsById(10L)).thenReturn(Optional.of(ownedOrder(userId)));
        when(userAddressRepository.findByAddressIdAndUser_UserId(20L, userId))
                .thenReturn(Optional.of(new UserAddress()));
        TimeSlot slot = futurePickupSlot();
        when(timeSlotRepository.findById(30L)).thenReturn(Optional.of(slot));
        when(slotCapacityService.isFull(slot)).thenReturn(true);

        assertThatThrownBy(() -> appointmentService.bookAppointment(pickupBooking(), userId))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(409));

        verify(orderService).cancelOrderAfterFailedBooking(10L);
        verify(appointmentRepository, never()).save(any(Appointment.class));
    }

    @Test
    void successfulBooking_doesNotCancelTheOrder() {
        Long userId = 1L;
        when(orderRepository.findWithDetailsById(10L)).thenReturn(Optional.of(ownedOrder(userId)));
        when(userAddressRepository.findByAddressIdAndUser_UserId(20L, userId))
                .thenReturn(Optional.of(new UserAddress()));
        TimeSlot slot = futurePickupSlot();
        when(timeSlotRepository.findById(30L)).thenReturn(Optional.of(slot));
        when(slotCapacityService.isFull(slot)).thenReturn(false);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        Appointment saved = appointmentService.bookAppointment(pickupBooking(), userId);

        assertThat(saved).isNotNull();
        verify(orderService, never()).cancelOrderAfterFailedBooking(anyLong());
    }
}
