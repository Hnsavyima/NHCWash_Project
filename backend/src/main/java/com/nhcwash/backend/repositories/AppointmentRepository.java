package com.nhcwash.backend.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nhcwash.backend.models.entities.Appointment;
import com.nhcwash.backend.models.enumerations.AppointmentStatus;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
    List<Appointment> findByOrder_OrderId(Long orderId);

    long countByAddress_AddressId(Long addressId);

    long countBySlot_SlotIdAndStatusNot(Long slotId, AppointmentStatus status);

    long countBySlot_SlotId(Long slotId);

    // Display views exclude CANCELLED appointments (released slots / failed-booking leftovers): the rows stay
    // in the DB but are display-filtered so they don't appear as ghost stops in the client or staff planning.
    @EntityGraph(attributePaths = {"slot", "order", "address"})
    @Query("SELECT a FROM Appointment a WHERE a.order.client.userId = :userId "
            + "AND a.status <> com.nhcwash.backend.models.enumerations.AppointmentStatus.CANCELLED "
            + "ORDER BY a.createdAt DESC")
    List<Appointment> findWithDetailsByClientUserId(@Param("userId") Long userId);

    @EntityGraph(attributePaths = { "slot", "order", "order.client", "address" })
    @Query("SELECT a FROM Appointment a "
            + "WHERE a.status <> com.nhcwash.backend.models.enumerations.AppointmentStatus.CANCELLED "
            + "ORDER BY a.slot.startAt ASC")
    List<Appointment> findAllForStaffPlanning();

    @EntityGraph(attributePaths = { "slot", "order", "order.client", "address" })
    @Query("SELECT a FROM Appointment a WHERE a.appointmentId = :id")
    Optional<Appointment> findWithStaffDetailsById(@Param("id") Long id);
}
