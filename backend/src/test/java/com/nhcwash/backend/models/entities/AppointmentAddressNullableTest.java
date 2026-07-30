package com.nhcwash.backend.models.entities;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import jakarta.persistence.EntityManager;

import com.nhcwash.backend.models.enumerations.AppointmentStatus;
import com.nhcwash.backend.models.enumerations.AppointmentType;
import com.nhcwash.backend.models.enumerations.FulfillmentMode;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.SlotType;

/**
 * Persistence-level regression for the IN_STORE booking bug.
 *
 * <p>{@code appointments.address_id} used to be mapped {@code nullable = false}, so the generated schema
 * carried a NOT NULL constraint. Once IN_STORE (shop drop-off/collection) orders started booking
 * appointments without an address, the INSERT failed with "Column 'address_id' cannot be null".
 * Mock-based service tests never caught it because they stub the repository away — this slice runs against
 * a real schema generated from the JPA mappings, so re-adding {@code nullable = false} fails here.
 */
@DataJpaTest
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "nhcwash.app.jwt-secret=test-secret-not-used-by-this-slice"
})
class AppointmentAddressNullableTest {

    @Autowired
    private EntityManager em;

    @Test
    void appointmentForAnInStoreOrder_persistsWithoutAnAddress() {
        Order order = persistedOrder(FulfillmentMode.IN_STORE);
        TimeSlot slot = persistedSlot();

        Appointment appointment = new Appointment();
        appointment.setOrder(order);
        appointment.setSlot(slot);
        appointment.setAddress(null);
        appointment.setAppointmentType(AppointmentType.PICKUP);
        appointment.setStatus(AppointmentStatus.BOOKED);

        assertThatCode(() -> {
            em.persist(appointment);
            em.flush();
        }).doesNotThrowAnyException();

        em.clear();
        Appointment reloaded = em.find(Appointment.class, appointment.getAppointmentId());
        assertThat(reloaded).isNotNull();
        assertThat(reloaded.getAddress()).isNull();
    }

    @Test
    void appointmentForAHomeDeliveryOrder_stillPersistsWithItsAddress() {
        User client = persistedClient("home@nhcwash.test");
        Order order = persistedOrder(FulfillmentMode.HOME_DELIVERY, client);
        TimeSlot slot = persistedSlot();

        UserAddress address = new UserAddress();
        address.setUser(client);
        address.setStreet("Rue du Test");
        address.setCity("Bruxelles");
        address.setCountry("Belgique");
        address.setIsDefault(true);
        em.persist(address);

        Appointment appointment = new Appointment();
        appointment.setOrder(order);
        appointment.setSlot(slot);
        appointment.setAddress(address);
        appointment.setAppointmentType(AppointmentType.DELIVERY);
        appointment.setStatus(AppointmentStatus.BOOKED);
        em.persist(appointment);
        em.flush();
        em.clear();

        Appointment reloaded = em.find(Appointment.class, appointment.getAppointmentId());
        assertThat(reloaded.getAddress()).isNotNull();
        assertThat(reloaded.getAddress().getCity()).isEqualTo("Bruxelles");
    }

    // --- fixtures -------------------------------------------------------------------------------

    private Order persistedOrder(FulfillmentMode mode) {
        return persistedOrder(mode, persistedClient(mode.name().toLowerCase() + "@nhcwash.test"));
    }

    private Order persistedOrder(FulfillmentMode mode, User client) {
        Order order = new Order();
        order.setClient(client);
        order.setStatus(OrderStatus.PENDING);
        order.setFulfillmentMode(mode);
        em.persist(order);
        return order;
    }

    private User persistedClient(String email) {
        Role role = new Role();
        role.setName("ROLE_CLIENT");
        em.persist(role);

        User client = new User();
        client.setRole(role);
        client.setFirstName("Test");
        client.setLastName("Client");
        client.setEmail(email);
        client.setPasswordHash("x");
        em.persist(client);
        return client;
    }

    private TimeSlot persistedSlot() {
        TimeSlot slot = new TimeSlot();
        slot.setSlotType(SlotType.PICKUP);
        slot.setStartAt(LocalDateTime.now().plusDays(1));
        slot.setEndAt(LocalDateTime.now().plusDays(1).plusHours(2));
        slot.setCapacityMax(8);
        slot.setIsActive(true);
        em.persist(slot);
        return slot;
    }
}
