package com.nhcwash.backend.services;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.OrderRequestDTO;
import com.nhcwash.backend.models.entities.Appointment;
import com.nhcwash.backend.models.entities.GlobalSettings;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.OrderItem;
import com.nhcwash.backend.models.enumerations.AppointmentStatus;
import com.nhcwash.backend.models.entities.Payment;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.CheckoutPaymentMode;
import com.nhcwash.backend.models.enumerations.FulfillmentMode;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.PaymentMethod;
import com.nhcwash.backend.models.enumerations.PaymentProvider;
import com.nhcwash.backend.models.enumerations.PaymentStatus;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.PaymentRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.util.OrderReferenceParser;
import com.nhcwash.backend.util.SecurityUtils;
import com.nhcwash.backend.util.TurnaroundCalculator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private static final String DELIVERY_FEE_CODE = "DELIVERY_FEE";

    private final OrderRepository orderRepository;
    private final ServiceRepository serviceRepository;
    private final UserRepository userRepository;
    private final PaymentRepository paymentRepository;
    private final StripeService stripeService;
    private final PaymentService paymentService;
    private final NotificationService notificationService;
    private final MailService mailService;
    private final GlobalSettingsService globalSettingsService;

    public Order createOrder(OrderRequestDTO dto, Long clientId) {
        User client = userRepository.findById(clientId).orElseThrow();
        CheckoutPaymentMode checkoutMode = dto.getCheckoutPaymentMode() != null
                ? dto.getCheckoutPaymentMode()
                : CheckoutPaymentMode.ONLINE;

        Order order = new Order();
        order.setClient(client);
        order.setCheckoutPaymentMode(checkoutMode);
        OrderStatus initialStatus = checkoutMode == CheckoutPaymentMode.CASH_ON_SITE
                ? OrderStatus.PENDING
                : OrderStatus.RECEIVED;
        order.changeStatus(initialStatus, client.getEmail());
        order.setInstructions(dto.getInstructions());
        order.setImmediateExecutionConsent(dto.isImmediateExecutionConsent());
        // Capture the UI language at checkout for the invoice's immutable language snapshot.
        if (dto.getLang() != null && !dto.getLang().isBlank()) {
            order.setCheckoutLanguage(com.nhcwash.backend.util.TranslationResolver.normalizeLang(dto.getLang()));
        }
        FulfillmentMode fulfillmentMode = dto.getFulfillmentMode() != null
                ? dto.getFulfillmentMode()
                : FulfillmentMode.HOME_DELIVERY;
        order.setFulfillmentMode(fulfillmentMode);

        Set<OrderItem> items = new LinkedHashSet<>();
        BigDecimal itemsSubtotal = BigDecimal.ZERO;
        for (var i : dto.getItems()) {
            com.nhcwash.backend.models.entities.Service s = serviceRepository.findById(i.getServiceId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Service introuvable"));

            // A hidden system service (e.g. the delivery fee) is never orderable directly by the client.
            // Express carries a systemCode but is a normal product, so it is NOT rejected here.
            if (s.isHiddenSystemService()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Ce service n'est pas disponible à la commande : " + s.getName());
            }

            // Server-side minimum quantity enforcement (e.g. 6 kg).
            if (s.getMinQuantity() != null && i.getQuantity() < s.getMinQuantity()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Quantité minimale pour « " + s.getName() + " » : " + s.getMinQuantity());
            }

            OrderItem item = new OrderItem();
            item.setService(s);
            item.setQuantity(i.getQuantity());
            item.setOrder(order);
            item.setArticleType(s.getName());
            item.setUnitPriceEstimated(s.getBasePrice());
            BigDecimal lineTotal = s.getBasePrice() != null
                    ? s.getBasePrice().multiply(BigDecimal.valueOf(i.getQuantity()))
                    : BigDecimal.ZERO;
            item.setLineTotalEstimated(lineTotal);
            itemsSubtotal = itemsSubtotal.add(lineTotal);
            items.add(item);
        }

        // Express is an add-on: an order whose only item is Express is invalid. Checked before the
        // minimum-order rule so the specific message wins over the generic minimum one.
        boolean hasExpress = items.stream().anyMatch(it -> it.getService() != null
                && TurnaroundCalculator.EXPRESS_SYSTEM_CODE.equals(it.getService().getSystemCode()));
        boolean hasRegularService = items.stream().anyMatch(it -> it.getService() != null
                && !TurnaroundCalculator.EXPRESS_SYSTEM_CODE.equals(it.getService().getSystemCode()));
        if (hasExpress && !hasRegularService) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "L'option Express doit accompagner au moins un service.");
        }

        // Order economics (minimum order + delivery fee). Each rule is disabled when its setting is null.
        GlobalSettings settings = globalSettingsService.getSettingsEntity();

        BigDecimal minimumOrder = settings.getMinimumOrderAmount();
        if (minimumOrder != null && itemsSubtotal.compareTo(minimumOrder) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le montant minimum de commande est de " + minimumOrder.toPlainString() + " €.");
        }

        BigDecimal deliveryFee = settings.getDeliveryFee();
        BigDecimal freeThreshold = settings.getFreeDeliveryThreshold();
        // Delivery fee applies to HOME_DELIVERY only — IN_STORE (drop-off/pick-up at the shop) is never charged.
        boolean feeApplies = fulfillmentMode == FulfillmentMode.HOME_DELIVERY
                && deliveryFee != null && deliveryFee.signum() > 0
                && (freeThreshold == null || itemsSubtotal.compareTo(freeThreshold) < 0);
        if (feeApplies) {
            com.nhcwash.backend.models.entities.Service feeService =
                    serviceRepository.findBySystemCode(DELIVERY_FEE_CODE).orElse(null);
            if (feeService == null) {
                log.warn("AUDIT delivery-fee-skipped: system service {} missing (order not blocked)", DELIVERY_FEE_CODE);
            } else {
                OrderItem feeItem = new OrderItem();
                feeItem.setService(feeService);
                feeItem.setQuantity(1);
                feeItem.setOrder(order);
                feeItem.setArticleType(feeService.getName());
                feeItem.setUnitPriceEstimated(deliveryFee);
                feeItem.setLineTotalEstimated(deliveryFee);
                items.add(feeItem);
            }
        }

        order.setItems(items);

        BigDecimal estimatedTotal = items.stream()
                .map(OrderItem::getLineTotalEstimated)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        order.setEstimatedTotal(estimatedTotal);
        order.setFinalTotal(null);

        Order saved = orderRepository.save(order);
        if (checkoutMode == CheckoutPaymentMode.CASH_ON_SITE) {
            Long id = saved.getOrderId();
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        mailService.sendPayOnSiteInstructions(id);
                    }
                });
            } else {
                mailService.sendPayOnSiteInstructions(id);
            }
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Order> findOrdersForClient(Long clientId) {
        return orderRepository.findByClient_UserIdOrderByCreatedAtDesc(clientId);
    }

    @Transactional(readOnly = true)
    public List<Order> findAllOrdersForStaff() {
        return orderRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public Order getOrderForStaff(Long orderId) {
        Order order = orderRepository.findWithDetailsById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable"));
        order.getStatusHistory().size(); // load the trail within the transaction for the DTO
        return order;
    }

    /**
     * Resolves {@code CMD-018} (or plain numeric id) then loads the order like {@link #getOrderForStaff(Long)}.
     */
    @Transactional(readOnly = true)
    public Order getOrderForStaffByReference(String reference) {
        Long id = OrderReferenceParser.tryParseOrderId(reference);
        if (id == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Référence de commande invalide");
        }
        return getOrderForStaff(id);
    }

    @Transactional(readOnly = true)
    public Order getOrderForClient(Long orderId, Long clientId) {
        Order order = orderRepository.findWithDetailsByIdAndClient_UserId(orderId, clientId)
                .orElseThrow(() -> {
                    if (orderRepository.existsById(orderId)) {
                        return new ResponseStatusException(HttpStatus.FORBIDDEN,
                                "Cette commande n'appartient pas à l'utilisateur");
                    }
                    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable");
                });
        order.getStatusHistory().size(); // load the trail within the transaction for the DTO
        return order;
    }

    /**
     * Staff workflow: advance order through operational statuses or cancel.
     */
    @Transactional
    public Order updateOrderStatus(Long orderId, OrderStatus newStatus) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable"));

        OrderStatus current = order.getStatus();
        if (current == newStatus) {
            return order;
        }

        validateStaffStatusTransition(current, newStatus);

        // Cancelling an order releases its slots: mark every non-cancelled appointment CANCELLED in the same
        // transaction. Occupancy is derived (SlotCapacityService counts status != CANCELLED), so this frees
        // capacity with no counter to touch. Idempotent — already-cancelled appointments are skipped. An order
        // can never leave CANCELLED (validateStaffStatusTransition forbids it), so no re-booking is needed;
        // if it ever could, the appointments would simply stay cancelled and new slots must be booked.
        if (newStatus == OrderStatus.CANCELLED) {
            for (Appointment appointment : order.getAppointments()) {
                if (appointment.getStatus() != AppointmentStatus.CANCELLED) {
                    appointment.setStatus(AppointmentStatus.CANCELLED);
                }
            }
        }

        order.getStatusHistory().size(); // initialise the lazy trail before appending (orphanRemoval safety)
        order.changeStatus(newStatus, SecurityUtils.currentUserEmailOrNull());
        Order saved = orderRepository.save(order);
        scheduleOrderStatusNotification(saved.getOrderId());
        return saved;
    }

    /**
     * Cancels an order whose checkout aborted at appointment booking (the capacity 409). Runs in its OWN
     * transaction ({@link Propagation#REQUIRES_NEW}) so the cancellation commits even though the booking
     * transaction rolls back when it throws the 409. Any appointment already booked for this order in the
     * same attempt (e.g. a pickup persisted before the delivery slot filled) is cancelled too, so nothing
     * is left dangling. Reuses {@link Order#changeStatus} for the status-history entry — no duplicated
     * history logic. No status-update email is sent: this is a silent cleanup of an order the client is
     * actively retrying, not a user-initiated cancellation.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void cancelOrderAfterFailedBooking(Long orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || order.getStatus() == OrderStatus.CANCELLED) {
            return;
        }
        for (Appointment appointment : order.getAppointments()) {
            if (appointment.getStatus() != AppointmentStatus.CANCELLED) {
                appointment.setStatus(AppointmentStatus.CANCELLED);
            }
        }
        order.getStatusHistory().size(); // initialise the lazy trail before appending (orphanRemoval safety)
        order.changeStatus(OrderStatus.CANCELLED, SecurityUtils.currentUserEmailOrNull());
        orderRepository.save(order);
        log.info("AUDIT order-auto-cancelled (booking-failed) orderId={} by={}",
                orderId, SecurityUtils.currentUserEmailOrNull());
    }

    private void scheduleOrderStatusNotification(Long orderId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    notificationService.sendOrderStatusUpdateEmail(orderId);
                }
            });
        } else {
            notificationService.sendOrderStatusUpdateEmail(orderId);
        }
    }

    /**
     * Staff may jump forward in the logistical chain (skipping intermediate steps), but not backward.
     * {@link OrderStatus#CANCELLED} is allowed from any non-terminal cancelled state.
     */
    private static void validateStaffStatusTransition(OrderStatus from, OrderStatus to) {
        if (to == OrderStatus.CANCELLED) {
            if (from == OrderStatus.CANCELLED) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La commande est déjà annulée.");
            }
            return;
        }
        if (from == OrderStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Impossible de modifier une commande annulée.");
        }
        List<OrderStatus> flow = Arrays.asList(
                OrderStatus.PENDING,
                OrderStatus.PAID,
                OrderStatus.RECEIVED,
                OrderStatus.PROCESSING,
                OrderStatus.READY,
                OrderStatus.DELIVERED);
        int currentIndex = flow.indexOf(from);
        int newIndex = flow.indexOf(to);
        if (currentIndex < 0 || newIndex < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Transition de statut non autorisée : " + from + " → " + to);
        }
        if (newIndex > currentIndex) {
            return;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Impossible de reculer le statut de la commande.");
    }

    /**
     * Refunds the succeeded payment for an order: Stripe API for online card payments, or manual metadata for
     * on-site (cash / terminal) payments.
     */
    @Transactional
    public Order refundOrder(Long orderId, String manualNoteNullable) {
        Order order = orderRepository.findWithDetailsById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable"));
        if (order.getRefundDate() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Commande déjà remboursée");
        }

        Payment succeeded = paymentRepository.findFirstByOrder_OrderIdAndStatus(orderId, PaymentStatus.SUCCEEDED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Aucun paiement réussi à rembourser"));

        LocalDateTime now = LocalDateTime.now();

        if (succeeded.getProvider() == PaymentProvider.STRIPE) {
            String txId = succeeded.getProviderTxId();
            String refundId = stripeService.refundStripePayment(txId);
            succeeded.setStatus(PaymentStatus.REFUNDED);
            order.setRefundDate(now);
            order.setRefundMethod("STRIPE_API");
            order.setRefundReference(refundId);
            paymentRepository.save(succeeded);
            Order saved = orderRepository.save(order);
            mailService.sendRefundConfirmation(saved);
            return saved;
        }

        if (succeeded.getProvider() == PaymentProvider.ONSITE) {
            String note = manualNoteNullable == null || manualNoteNullable.isBlank()
                    ? "Remboursement manuel (magasin)"
                    : manualNoteNullable.trim();
            succeeded.setStatus(PaymentStatus.REFUNDED);
            order.setRefundDate(now);
            order.setRefundMethod(succeeded.getMethod() == PaymentMethod.CASH ? "MANUAL_CASH" : "MANUAL_POS");
            order.setRefundReference(note);
            paymentRepository.save(succeeded);
            Order saved = orderRepository.save(order);
            mailService.sendRefundConfirmation(saved);
            return saved;
        }

        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Remboursement non pris en charge pour cette méthode de paiement");
    }

    /**
     * Staff / admin: mark order as paid after receiving funds manually (cash or physical terminal).
     * Delegates to {@link PaymentService#recordOnsiteManualPayment}; payment method is persisted as CASH or
     * POS_TERMINAL (counter / external terminal).
     */
    @Transactional
    public Order markOrderAsPaidManually(Long orderId, PaymentMethod method, String actorEmail) {
        PaymentMethod m = method != null ? method : PaymentMethod.CASH;
        if (m != PaymentMethod.CASH && m != PaymentMethod.POS_TERMINAL) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Méthode non autorisée (utilisez CASH ou POS_TERMINAL)");
        }
        if (paymentRepository.existsByOrder_OrderIdAndStatus(orderId, PaymentStatus.SUCCEEDED)) {
            log.info("Order {} mark-as-paid: already has succeeded payment (actor={})", orderId, actorEmail);
        } else {
            paymentService.recordOnsiteManualPayment(orderId, m);
            log.info("Order {} marked as PAID manually (method={}, actor={})", orderId, m, actorEmail);
        }
        return orderRepository.findWithDetailsById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable"));
    }
}
