package com.nhcwash.backend.services;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nhcwash.backend.models.entities.Appointment;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.TimeSlot;
import com.nhcwash.backend.models.enumerations.AppointmentStatus;
import com.nhcwash.backend.models.enumerations.AppointmentType;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.repositories.AppointmentRepository;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.PaymentRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.UserRepository;

/**
 * Phase 4: cancelling an order releases its slots. Occupancy is derived (SlotCapacityService counts
 * appointments with status != CANCELLED), so setting the appointments to CANCELLED frees capacity with
 * no counter to touch. A stateful mock over a shared appointment list lets us assert the capacity change
 * through the real SlotCapacityService without a database.
 */
@ExtendWith(MockitoExtension.class)
class OrderCancellationSlotReleaseTest {

    @Mock private OrderRepository orderRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private ServiceRepository serviceRepository;
    @Mock private UserRepository userRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private StripeService stripeService;
    @Mock private PaymentService paymentService;
    @Mock private NotificationService notificationService;
    @Mock private MailService mailService;
    @Mock private GlobalSettingsService globalSettingsService;
    @Mock private StaffNotificationService staffNotificationService;

    private OrderService orderService;
    private SlotCapacityService slotCapacityService;

    private static final long ORDER_ID = 50L;
    private static final long SLOT_ID = 1L;

    private TimeSlot slot;
    private List<Appointment> appointments;
    private Order order;

    private static Appointment appointment(AppointmentType type, TimeSlot slot) {
        Appointment a = new Appointment();
        a.setAppointmentType(type);
        a.setStatus(AppointmentStatus.BOOKED);
        a.setSlot(slot);
        return a;
    }

    @BeforeEach
    void setUp() {
        orderService = new OrderService(orderRepository, serviceRepository, userRepository, paymentRepository,
                stripeService, paymentService, notificationService, mailService, globalSettingsService,
                staffNotificationService);
        slotCapacityService = new SlotCapacityService(appointmentRepository);

        slot = new TimeSlot();
        slot.setSlotId(SLOT_ID);
        slot.setCapacityMax(8);

        appointments = new ArrayList<>(List.of(
                appointment(AppointmentType.PICKUP, slot),
                appointment(AppointmentType.DELIVERY, slot)));

        order = new Order();
        order.setOrderId(ORDER_ID);
        order.setStatus(OrderStatus.PROCESSING);
        order.setAppointments(appointments);

        lenient().when(orderRepository.findById(ORDER_ID)).thenReturn(Optional.of(order));
        lenient().when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        // Derived occupancy: count the live appointments that are not cancelled.
        lenient().when(appointmentRepository.countBySlot_SlotIdAndStatusNot(SLOT_ID, AppointmentStatus.CANCELLED))
                .thenAnswer(inv -> appointments.stream().filter(a -> a.getStatus() != AppointmentStatus.CANCELLED).count());
    }

    @Test
    void cancellingOrderCancelsAppointmentsAndFreesCapacity() {
        assertEquals(6, slotCapacityService.remainingCapacity(slot), "two booked → 6 of 8 left before cancel");

        orderService.updateOrderStatus(ORDER_ID, OrderStatus.CANCELLED);

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        appointments.forEach(a -> assertEquals(AppointmentStatus.CANCELLED, a.getStatus()));
        assertEquals(8, slotCapacityService.remainingCapacity(slot), "capacity fully released after cancel");
    }

    @Test
    void secondCancellationIsANoOp() {
        orderService.updateOrderStatus(ORDER_ID, OrderStatus.CANCELLED);
        assertDoesNotThrow(() -> orderService.updateOrderStatus(ORDER_ID, OrderStatus.CANCELLED));
        appointments.forEach(a -> assertEquals(AppointmentStatus.CANCELLED, a.getStatus()));
        assertEquals(8, slotCapacityService.remainingCapacity(slot));
    }
}
