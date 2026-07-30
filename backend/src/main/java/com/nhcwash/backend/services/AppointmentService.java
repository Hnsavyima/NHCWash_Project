package com.nhcwash.backend.services;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.AppointmentBookingRequestDTO;
import com.nhcwash.backend.models.entities.Appointment;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.TimeSlot;
import com.nhcwash.backend.models.entities.UserAddress;
import com.nhcwash.backend.models.enumerations.AppointmentStatus;
import com.nhcwash.backend.models.enumerations.AppointmentType;
import com.nhcwash.backend.models.enumerations.CheckoutPaymentMode;
import com.nhcwash.backend.models.enumerations.FulfillmentMode;
import com.nhcwash.backend.models.enumerations.SlotType;
import com.nhcwash.backend.util.AuditLog;
import com.nhcwash.backend.util.TurnaroundCalculator;
import com.nhcwash.backend.repositories.AppointmentRepository;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.TimeSlotRepository;
import com.nhcwash.backend.repositories.UserAddressRepository;
import com.nhcwash.backend.util.Messages;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AppointmentService {

    private final OrderRepository orderRepository;
    private final UserAddressRepository userAddressRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final AppointmentRepository appointmentRepository;
    private final SlotCapacityService slotCapacityService;
    private final OrderService orderService;
    private final MailService mailService;

    private static final DateTimeFormatter EARLIEST_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Transactional(readOnly = true)
    public List<Appointment> listAppointmentsForClient(Long userId) {
        return appointmentRepository.findWithDetailsByClientUserId(userId);
    }

    @Transactional(readOnly = true)
    public List<Appointment> listAllForStaffPlanning() {
        return appointmentRepository.findAllForStaffPlanning();
    }

    @Transactional
    public Appointment bookAppointment(AppointmentBookingRequestDTO dto, Long userId) {
        Order order = orderRepository.findWithDetailsById(dto.getOrderId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, Messages.get("error.order.notFound")));
        if (!order.getClient().getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, Messages.get("error.order.notOwned"));
        }

        // HOME_DELIVERY requires a client address; IN_STORE (shop drop-off/collection) ignores it.
        UserAddress address = null;
        if (order.getFulfillmentMode() == FulfillmentMode.IN_STORE) {
            address = null;
        } else {
            if (dto.getAddressId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        Messages.get("error.appointment.addressRequired"));
            }
            address = userAddressRepository.findByAddressIdAndUser_UserId(dto.getAddressId(), userId)
                    .orElseThrow(() -> {
                        if (userAddressRepository.existsById(dto.getAddressId())) {
                            return new ResponseStatusException(HttpStatus.FORBIDDEN,
                                    Messages.get("error.appointment.addressNotOwned"));
                        }
                        return new ResponseStatusException(HttpStatus.NOT_FOUND, Messages.get("error.appointment.addressNotFound"));
                    });
        }

        TimeSlot slot = timeSlotRepository.findById(dto.getTimeSlotId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, Messages.get("error.appointment.slotNotFound")));

        if (!Boolean.TRUE.equals(slot.getIsActive())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, Messages.get("error.appointment.slotUnavailable"));
        }

        SlotType expectedSlotType = SlotType.valueOf(dto.getType().name());
        if (!slot.getSlotType().equals(expectedSlotType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    Messages.get("error.appointment.slotTypeMismatch"));
        }

        if (slot.getStartAt().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, Messages.get("error.appointment.slotInPast"));
        }

        // Dynamic turnaround: a DELIVERY (home delivery or in-store collection) must start at least
        // computeTurnaroundHours after the pickup/drop-off slot ends. Real server-side enforcement so the
        // paid Express service can't be bypassed via direct API calls. Client booking path ONLY — the staff
        // reschedule path (rescheduleForStaff) intentionally has no such guard.
        if (dto.getType() == AppointmentType.DELIVERY) {
            Appointment pickup = appointmentRepository.findByOrder_OrderId(order.getOrderId()).stream()
                    .filter(a -> a.getAppointmentType() == AppointmentType.PICKUP
                            && a.getStatus() != AppointmentStatus.CANCELLED)
                    .findFirst()
                    .orElse(null);
            if (pickup == null || pickup.getSlot() == null || pickup.getSlot().getEndAt() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        Messages.get("error.appointment.pickupFirst"));
            }
            int turnaroundHours = TurnaroundCalculator.computeTurnaroundHours(order);
            LocalDateTime earliest = pickup.getSlot().getEndAt().plusHours(turnaroundHours);
            if (slot.getStartAt().isBefore(earliest)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        Messages.get("error.appointment.deliveryTooEarly",
                                earliest.format(EARLIEST_FMT), turnaroundHours));
            }
        }

        if (slotCapacityService.isFull(slot)) {
            // The checkout attempt aborts here: auto-cancel the order created earlier in this same attempt
            // (and any sibling appointment already booked) so no orphan is left behind. Runs in its own
            // transaction so it survives this method's rollback when the 409 is thrown below.
            try {
                orderService.cancelOrderAfterFailedBooking(order.getOrderId());
            } catch (RuntimeException cleanupError) {
                AuditLog.warn("AUDIT order-auto-cancel failed after booking conflict orderId={}: {}",
                        order.getOrderId(), cleanupError.toString());
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, Messages.get("error.appointment.slotFull"));
        }

        Appointment appointment = new Appointment();
        appointment.setSlot(slot);
        appointment.setOrder(order);
        appointment.setAddress(address);
        appointment.setAppointmentType(dto.getType());
        appointment.setStatus(AppointmentStatus.BOOKED);

        Appointment saved = appointmentRepository.save(appointment);
        notifyPayOnSiteWhenBookingIsComplete(order, dto.getType());
        return saved;
    }

    /**
     * Envoie les instructions de paiement sur place (et son QR code) une fois la réservation TERMINÉE.
     *
     * <p>Ce mail partait auparavant à la création de la commande, avant toute réservation de créneau : un
     * client dont la réservation échouait ensuite recevait quand même un QR code pour une commande
     * inexploitable. Le déclencheur est maintenant la réservation du rendez-vous de LIVRAISON, qui clôt le
     * parcours — la règle « la collecte doit être réservée avant la livraison », vérifiée plus haut dans
     * cette même méthode, garantit que les deux rendez-vous existent à cet instant.
     *
     * <p>L'envoi est différé après le commit : pas de mail si la transaction est finalement annulée. Hors
     * transaction (test unitaire), rien n'est envoyé — comportement voulu.
     *
     * <p>Ne concerne que le paiement sur place. Le parcours Stripe garde son propre reçu, déclenché par la
     * confirmation de paiement, et n'est pas touché ici.
     */
    private void notifyPayOnSiteWhenBookingIsComplete(Order order, AppointmentType justBooked) {
        if (justBooked != AppointmentType.DELIVERY
                || order.getCheckoutPaymentMode() != CheckoutPaymentMode.CASH_ON_SITE) {
            return;
        }
        Long orderId = order.getOrderId();
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                mailService.sendPayOnSiteInstructions(orderId);
            }
        });
    }

    /**
     * Employee/admin: move appointment to another time slot on a given calendar day.
     */
    @Transactional
    public Appointment rescheduleForStaff(Long appointmentId, LocalDate newDate, Long newTimeSlotId) {
        Appointment appointment = appointmentRepository.findWithStaffDetailsById(appointmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rendez-vous introuvable"));

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rendez-vous annulé");
        }
        if (appointment.getAppointmentType() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type de rendez-vous manquant");
        }

        TimeSlot oldSlot = appointment.getSlot();
        TimeSlot newSlot = timeSlotRepository.findById(newTimeSlotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Créneau introuvable"));

        if (!Boolean.TRUE.equals(newSlot.getIsActive())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ce créneau n'est plus disponible");
        }

        if (newSlot.getStartAt() == null || !newDate.equals(newSlot.getStartAt().toLocalDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La date ne correspond pas au créneau choisi");
        }

        SlotType expectedType = SlotType.valueOf(appointment.getAppointmentType().name());
        if (!newSlot.getSlotType().equals(expectedType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le type de créneau ne correspond pas au rendez-vous");
        }

        if (newSlot.getStartAt().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ce créneau est déjà passé");
        }

        Long oldSlotId = oldSlot != null ? oldSlot.getSlotId() : null;
        if (oldSlotId == null || !newSlot.getSlotId().equals(oldSlotId)) {
            if (slotCapacityService.isFull(newSlot)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Plus de place disponible sur ce créneau");
            }
        }

        appointment.setSlot(newSlot);
        appointment.setStatus(AppointmentStatus.RESCHEDULED);
        appointmentRepository.save(appointment);

        return appointmentRepository.findWithStaffDetailsById(appointmentId).orElse(appointment);
    }
}
