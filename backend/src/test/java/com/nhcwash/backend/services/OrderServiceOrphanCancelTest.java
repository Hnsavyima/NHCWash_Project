package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nhcwash.backend.models.entities.Appointment;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.enumerations.AppointmentStatus;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.PaymentRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.UserRepository;

/**
 * Unit cover for the orphan-order cleanup ({@link OrderService#cancelOrderAfterFailedBooking}). Exercises
 * the two checkout-failure shapes: the first appointment failing (order has no appointment yet) and the
 * second failing (a sibling pickup appointment already exists and must not be left dangling).
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceOrphanCancelTest {

    @Mock private OrderRepository orderRepository;
    @Mock private ServiceRepository serviceRepository;
    @Mock private UserRepository userRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private StripeService stripeService;
    @Mock private PaymentService paymentService;
    @Mock private NotificationService notificationService;
    @Mock private MailService mailService;

    @InjectMocks private OrderService orderService;

    private Order orderWithStatus(OrderStatus status) {
        Order order = new Order();
        order.setOrderId(10L);
        order.setStatus(status);
        return order;
    }

    @Test
    void firstAppointmentFailed_cancelsOrderAndRecordsHistory() {
        Order order = orderWithStatus(OrderStatus.RECEIVED);
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));

        orderService.cancelOrderAfterFailedBooking(10L);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getStatusHistory()).hasSize(1);
        assertThat(order.getStatusHistory().get(0).getNewStatus()).isEqualTo(OrderStatus.CANCELLED);
        verify(orderRepository).save(order);
    }

    @Test
    void secondAppointmentFailed_cancelsOrderAndTheDanglingSiblingAppointment() {
        Order order = orderWithStatus(OrderStatus.RECEIVED);
        Appointment pickupAlreadyBooked = new Appointment();
        pickupAlreadyBooked.setStatus(AppointmentStatus.BOOKED);
        order.getAppointments().add(pickupAlreadyBooked);
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));

        orderService.cancelOrderAfterFailedBooking(10L);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(pickupAlreadyBooked.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        assertThat(order.getStatusHistory()).hasSize(1);
        verify(orderRepository).save(order);
    }

    @Test
    void alreadyCancelledOrder_isANoOp() {
        Order order = orderWithStatus(OrderStatus.CANCELLED);
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));

        orderService.cancelOrderAfterFailedBooking(10L);

        assertThat(order.getStatusHistory()).isEmpty();
        verify(orderRepository, never()).save(any(Order.class));
    }
}
