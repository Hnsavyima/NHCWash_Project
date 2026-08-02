package com.nhcwash.backend.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.nhcwash.backend.models.entities.Appointment;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.enumerations.AppointmentStatus;
import com.nhcwash.backend.models.enumerations.AppointmentType;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.PaymentRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.UserRepository;

/**
 * Balayage des commandes abandonnées : seule une commande à ZÉRO rendez-vous et plus âgée que le délai de
 * grâce doit être annulée.
 *
 * <p>Le test fait tourner le <b>vrai</b> {@link OrderService} — l'annulation observée est donc celle du
 * chemin de production, pas une simulation. Seul le dépôt est simulé : son {@code thenAnswer} réévalue le
 * prédicat de la requête JPQL (statut initial, {@code createdAt < cutoff}, aucun rendez-vous) sur un jeu de
 * commandes en mémoire. C'est ce qui rend les cas négatifs porteurs de sens : ils vérifient que le service
 * transmet le bon seuil temporel, calculé depuis {@code graceMinutes}, et que les deux commandes à épargner
 * sortent bien du périmètre.
 */
@ExtendWith(MockitoExtension.class)
class AbandonedOrderCleanupServiceTest {

    @Mock private OrderRepository orderRepository;
    @Mock private ServiceRepository serviceRepository;
    @Mock private UserRepository userRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private StripeService stripeService;
    @Mock private PaymentService paymentService;
    @Mock private NotificationService notificationService;
    @Mock private MailService mailService;
    @Mock private GlobalSettingsService globalSettingsService;
    @Mock private StaffNotificationService staffNotificationService;

    private AbandonedOrderCleanupService cleanupService;

    private static final long GRACE_MINUTES = 60;

    /** Abandonnée il y a 3 h, mais elle DÉTIENT un créneau : réservation réelle, jamais balayée. */
    private static final long ID_WITH_APPOINTMENT = 301L;
    /** Sans rendez-vous, mais créée il y a 10 min : le client peut encore être en train de choisir. */
    private static final long ID_WITHIN_GRACE = 302L;
    /** Sans rendez-vous et créée il y a 3 h : inexploitable, c'est la seule à annuler. */
    private static final long ID_ABANDONED = 303L;
    /**
     * Client de passage : dépose son linge au comptoir et paie sur place. Ni collecte ni livraison à
     * planifier, donc ZÉRO rendez-vous — définitivement, et légitimement. Vente réelle et soldée.
     */
    private static final long ID_PAID_WALK_IN = 304L;

    private List<Order> allOrders;

    private static Order order(long id, OrderStatus status, LocalDateTime createdAt, boolean withAppointment) {
        Order o = new Order();
        o.setOrderId(id);
        o.setStatus(status);
        o.setCreatedAt(createdAt);
        List<Appointment> appointments = new ArrayList<>();
        if (withAppointment) {
            Appointment a = new Appointment();
            a.setAppointmentType(AppointmentType.PICKUP);
            a.setStatus(AppointmentStatus.BOOKED);
            a.setOrder(o);
            appointments.add(a);
        }
        o.setAppointments(appointments);
        return o;
    }

    private Order find(long id) {
        return allOrders.stream()
                .filter(o -> o.getOrderId() == id)
                .findFirst()
                .orElseThrow();
    }

    @BeforeEach
    void setUp() {
        OrderService orderService = new OrderService(orderRepository, serviceRepository, userRepository,
                paymentRepository, stripeService, paymentService, notificationService, mailService,
                globalSettingsService, staffNotificationService);
        cleanupService = new AbandonedOrderCleanupService(orderRepository, orderService);
        ReflectionTestUtils.setField(cleanupService, "graceMinutes", GRACE_MINUTES);

        LocalDateTime now = LocalDateTime.now();
        allOrders = new ArrayList<>(List.of(
                order(ID_WITH_APPOINTMENT, OrderStatus.PENDING, now.minusHours(3), true),
                order(ID_WITHIN_GRACE, OrderStatus.PENDING, now.minusMinutes(10), false),
                order(ID_ABANDONED, OrderStatus.RECEIVED, now.minusHours(3), false),
                order(ID_PAID_WALK_IN, OrderStatus.PAID, now.minusHours(3), false)));

        // Réévalue le prédicat de la requête JPQL sur le jeu en mémoire, avec les arguments réellement
        // transmis par le service — c'est le seuil calculé par celui-ci qui est mis à l'épreuve.
        lenient().when(orderRepository.findAbandonedOrderIdsWithoutAppointments(any(), any(), any()))
                .thenAnswer(inv -> {
                    Collection<OrderStatus> statuses = inv.getArgument(0);
                    LocalDateTime cutoff = inv.getArgument(1);
                    return allOrders.stream()
                            .filter(o -> statuses.contains(o.getStatus()))
                            .filter(o -> o.getCreatedAt().isBefore(cutoff))
                            .filter(o -> o.getAppointments().isEmpty())
                            .map(Order::getOrderId)
                            .toList();
                });

        lenient().when(orderRepository.findById(any()))
                .thenAnswer(inv -> allOrders.stream()
                        .filter(o -> o.getOrderId().equals(inv.getArgument(0)))
                        .findFirst());
        lenient().when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void orderHoldingAnAppointmentIsNeverCancelled() {
        cleanupService.run();

        assertEquals(OrderStatus.PENDING, find(ID_WITH_APPOINTMENT).getStatus(),
                "une commande détenant un créneau est une réservation réelle : jamais balayée");
        assertEquals(AppointmentStatus.BOOKED, find(ID_WITH_APPOINTMENT).getAppointments().get(0).getStatus(),
                "son rendez-vous reste réservé, la capacité du créneau n'est pas libérée");
    }

    @Test
    void orderWithoutAppointmentsWithinGracePeriodIsNotCancelled() {
        cleanupService.run();

        assertEquals(OrderStatus.PENDING, find(ID_WITHIN_GRACE).getStatus(),
                "créée il y a 10 min : le client peut encore être en train de choisir ses créneaux");
    }

    @Test
    void orderWithoutAppointmentsPastGracePeriodIsCancelled() {
        int cancelled = cleanupService.run();

        assertEquals(1, cancelled, "une seule commande remplit les conditions du balayage");
        assertEquals(OrderStatus.CANCELLED, find(ID_ABANDONED).getStatus());
        assertTrue(find(ID_ABANDONED).getStatusHistory().stream()
                        .anyMatch(h -> h.getNewStatus() == OrderStatus.CANCELLED),
                "l'annulation passe par Order#changeStatus, donc elle est historisée");
    }

    /**
     * Le cas qui coûterait le plus cher à rater : une commande PAYÉE à zéro rendez-vous a exactement la même
     * forme qu'un panier abandonné, seul le paiement les distingue. C'est le client de passage, réglé au
     * comptoir. L'annuler détruirait une vente réelle et soldée.
     */
    @Test
    void paidOrderWithoutAppointmentsPastGracePeriodIsNeverCancelled() {
        int cancelled = cleanupService.run();

        assertEquals(OrderStatus.PAID, find(ID_PAID_WALK_IN).getStatus(),
                "PAID est hors périmètre : client de passage payé au comptoir, pas un panier abandonné");
        assertEquals(1, cancelled,
                "seule la commande abandonnée est annulée — la vente au comptoir n'est pas comptée");
    }

    @Test
    void sweepIsDisabledWhenGracePeriodIsNotPositive() {
        ReflectionTestUtils.setField(cleanupService, "graceMinutes", 0L);

        assertEquals(0, cleanupService.run());
        allOrders.forEach(o -> assertTrue(o.getStatus() != OrderStatus.CANCELLED,
                "un délai de grâce nul désactive le balayage : aucune commande touchée"));
    }
}
