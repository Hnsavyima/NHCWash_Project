package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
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
import com.nhcwash.backend.models.enumerations.AppointmentStatus;
import com.nhcwash.backend.models.enumerations.AppointmentType;
import com.nhcwash.backend.models.enumerations.FulfillmentMode;
import com.nhcwash.backend.models.enumerations.SlotType;
import com.nhcwash.backend.repositories.AppointmentRepository;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.TimeSlotRepository;
import com.nhcwash.backend.repositories.UserAddressRepository;

/**
 * Phase 2b address rule on the client booking path, for BOTH booking calls (dépôt/PICKUP and retrait/DELIVERY):
 *
 * <ul>
 *   <li>IN_STORE (atelier) → no address: booking succeeds with a null address, and any addressId sent by a
 *       client is ignored (never looked up, never attached);</li>
 *   <li>HOME_DELIVERY → address required: a missing addressId is rejected with 400.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class AppointmentServiceFulfillmentAddressTest {

    private static final Long USER_ID = 1L;
    private static final Long ORDER_ID = 10L;
    private static final Long SLOT_ID = 30L;

    @Mock private OrderRepository orderRepository;
    @Mock private UserAddressRepository userAddressRepository;
    @Mock private TimeSlotRepository timeSlotRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private SlotCapacityService slotCapacityService;
    @Mock private OrderService orderService;

    @InjectMocks private AppointmentService appointmentService;

    @Test
    void inStorePickup_withoutAddress_isBookedWithANullAddress() {
        givenOrder(FulfillmentMode.IN_STORE);
        TimeSlot slot = givenFutureSlot(SlotType.PICKUP);
        when(slotCapacityService.isFull(slot)).thenReturn(false);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        Appointment saved = appointmentService.bookAppointment(booking(AppointmentType.PICKUP, null), USER_ID);

        assertThat(saved.getAddress()).isNull();
        assertThat(saved.getStatus()).isEqualTo(AppointmentStatus.BOOKED);
        verifyNoInteractions(userAddressRepository);
    }

    @Test
    void inStoreCollection_withoutAddress_isBookedWithANullAddress() {
        Order order = givenOrder(FulfillmentMode.IN_STORE);
        TimeSlot slot = givenFutureSlot(SlotType.DELIVERY);
        when(appointmentRepository.findByOrder_OrderId(ORDER_ID)).thenReturn(List.of(bookedPickup(order)));
        when(slotCapacityService.isFull(slot)).thenReturn(false);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        Appointment saved = appointmentService.bookAppointment(booking(AppointmentType.DELIVERY, null), USER_ID);

        assertThat(saved.getAddress()).isNull();
        verifyNoInteractions(userAddressRepository);
    }

    @Test
    void inStore_ignoresAnAddressIdSentByTheClient() {
        givenOrder(FulfillmentMode.IN_STORE);
        TimeSlot slot = givenFutureSlot(SlotType.PICKUP);
        when(slotCapacityService.isFull(slot)).thenReturn(false);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        Appointment saved = appointmentService.bookAppointment(booking(AppointmentType.PICKUP, 20L), USER_ID);

        assertThat(saved.getAddress()).isNull();
        verifyNoInteractions(userAddressRepository);
    }

    @Test
    void homeDeliveryPickup_withoutAddress_isRejectedWith400() {
        givenOrder(FulfillmentMode.HOME_DELIVERY);

        assertThatThrownBy(() -> appointmentService.bookAppointment(booking(AppointmentType.PICKUP, null), USER_ID))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(400));

        verify(appointmentRepository, never()).save(any(Appointment.class));
        verify(orderService, never()).cancelOrderAfterFailedBooking(anyLong());
    }

    @Test
    void homeDeliveryDelivery_withoutAddress_isRejectedWith400() {
        givenOrder(FulfillmentMode.HOME_DELIVERY);

        assertThatThrownBy(() -> appointmentService.bookAppointment(booking(AppointmentType.DELIVERY, null), USER_ID))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(400));

        verify(appointmentRepository, never()).save(any(Appointment.class));
    }

    // --- fixtures -------------------------------------------------------------------------------

    private Order givenOrder(FulfillmentMode mode) {
        User client = new User();
        client.setUserId(USER_ID);
        Order order = new Order();
        order.setOrderId(ORDER_ID);
        order.setClient(client);
        order.setFulfillmentMode(mode);
        when(orderRepository.findWithDetailsById(ORDER_ID)).thenReturn(Optional.of(order));
        return order;
    }

    private TimeSlot givenFutureSlot(SlotType type) {
        TimeSlot slot = new TimeSlot();
        slot.setSlotId(SLOT_ID);
        slot.setIsActive(true);
        slot.setSlotType(type);
        // Far enough ahead to clear the 48h default turnaround guard on DELIVERY bookings.
        slot.setStartAt(LocalDateTime.now().plusDays(5));
        slot.setEndAt(LocalDateTime.now().plusDays(5).plusHours(2));
        slot.setCapacityMax(8);
        when(timeSlotRepository.findById(SLOT_ID)).thenReturn(Optional.of(slot));
        return slot;
    }

    /** An already-booked dépôt (PICKUP) appointment, as required before a retrait/DELIVERY can be booked. */
    private Appointment bookedPickup(Order order) {
        TimeSlot pickupSlot = new TimeSlot();
        pickupSlot.setSlotId(29L);
        pickupSlot.setSlotType(SlotType.PICKUP);
        pickupSlot.setStartAt(LocalDateTime.now().plusDays(1));
        pickupSlot.setEndAt(LocalDateTime.now().plusDays(1).plusHours(2));

        Appointment pickup = new Appointment();
        pickup.setAppointmentId(99L);
        pickup.setOrder(order);
        pickup.setSlot(pickupSlot);
        pickup.setAppointmentType(AppointmentType.PICKUP);
        pickup.setStatus(AppointmentStatus.BOOKED);
        return pickup;
    }

    private AppointmentBookingRequestDTO booking(AppointmentType type, Long addressId) {
        AppointmentBookingRequestDTO dto = new AppointmentBookingRequestDTO();
        dto.setOrderId(ORDER_ID);
        dto.setTimeSlotId(SLOT_ID);
        dto.setAddressId(addressId);
        dto.setType(type);
        return dto;
    }
}
