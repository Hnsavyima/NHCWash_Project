package com.nhcwash.backend.services;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.ItemRequestDTO;
import com.nhcwash.backend.models.dtos.OrderRequestDTO;
import com.nhcwash.backend.models.entities.GlobalSettings;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.Service;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.CheckoutPaymentMode;
import com.nhcwash.backend.models.enumerations.FulfillmentMode;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.PricingUnit;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.PaymentRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.UserRepository;

/**
 * Accrochage de la notification {@code ORDER_PLACED} à la création de commande.
 *
 * <p>Le test qui compte est {@link #notificationFailureNeverBreaksOrderCreation()} :
 * {@code createOrder} est le chemin le plus sensible de l'application, et la notification ne doit jamais
 * pouvoir le faire échouer. Le reste vérifie que l'événement part une fois et une seule, pour les deux
 * modes de paiement comme pour les deux modes de retrait.
 *
 * <p>Montage Mockito pur, sans contexte Spring : hors transaction,
 * {@code scheduleOrderPlacedStaffNotification} exécute l'appel immédiatement (même repli que
 * {@code scheduleOrderStatusNotification}), ce qui rend l'effet observable ici.
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceStaffNotificationTest {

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

    @InjectMocks private OrderService orderService;

    private static final long CLIENT_ID = 7L;
    private static final long CHEMISE_ID = 200L;
    private static final long SAVED_ORDER_ID = 910L;
    private static final BigDecimal CHEMISE_PRICE = new BigDecimal("5.00");

    @BeforeEach
    void setUp() {
        User client = new User();
        client.setUserId(CLIENT_ID);
        client.setEmail("client@example.com");
        lenient().when(userRepository.findById(CLIENT_ID)).thenReturn(Optional.of(client));

        Service chemise = new Service();
        chemise.setServiceId(CHEMISE_ID);
        chemise.setName("Chemise lavée et repassée");
        chemise.setPricingUnit(PricingUnit.PER_ITEM);
        chemise.setBasePrice(CHEMISE_PRICE);
        lenient().when(serviceRepository.findById(CHEMISE_ID)).thenReturn(Optional.of(chemise));

        // Aucune règle économique active : ce test ne porte que sur l'accrochage de la notification.
        lenient().when(globalSettingsService.getSettingsEntity()).thenReturn(new GlobalSettings());

        // save() attribue un id, comme le ferait la base : c'est cet id que la notification doit recevoir.
        lenient().when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setOrderId(SAVED_ORDER_ID);
            return o;
        });
    }

    private static OrderRequestDTO request(CheckoutPaymentMode paymentMode, FulfillmentMode fulfillmentMode) {
        ItemRequestDTO item = new ItemRequestDTO();
        item.setServiceId(CHEMISE_ID);
        item.setQuantity(4);

        OrderRequestDTO dto = new OrderRequestDTO();
        dto.setItems(List.of(item));
        dto.setCheckoutPaymentMode(paymentMode);
        dto.setFulfillmentMode(fulfillmentMode);
        return dto;
    }

    @Test
    @DisplayName("Une commande en ligne déclenche exactement une notification ORDER_PLACED")
    void onlineOrderNotifiesStaffOnce() {
        Order created = orderService.createOrder(
                request(CheckoutPaymentMode.ONLINE, FulfillmentMode.HOME_DELIVERY), CLIENT_ID);

        assertEquals(OrderStatus.RECEIVED, created.getStatus());
        verify(staffNotificationService, times(1)).createOrderPlacedNotifications(SAVED_ORDER_ID);
    }

    @Test
    @DisplayName("Une commande payée sur place déclenche la même notification, une seule fois")
    void cashOnSiteOrderNotifiesStaffOnce() {
        // CASH_ON_SITE impose le retrait en magasin (règle métier de createOrder).
        Order created = orderService.createOrder(
                request(CheckoutPaymentMode.CASH_ON_SITE, FulfillmentMode.IN_STORE), CLIENT_ID);

        assertEquals(OrderStatus.PENDING, created.getStatus());
        verify(staffNotificationService, times(1)).createOrderPlacedNotifications(SAVED_ORDER_ID);
    }

    @Test
    @DisplayName("La notification reçoit l'identifiant attribué au moment de l'enregistrement")
    void notificationReceivesPersistedOrderId() {
        orderService.createOrder(request(CheckoutPaymentMode.ONLINE, FulfillmentMode.IN_STORE), CLIENT_ID);
        verify(staffNotificationService).createOrderPlacedNotifications(eq(SAVED_ORDER_ID));
    }

    /**
     * LE test de sûreté : l'écriture de la notification explose, la commande doit exister quand même et
     * l'appelant ne doit rien voir.
     */
    @Test
    @DisplayName("Si la notification échoue, la commande est créée normalement et l'exception ne remonte pas")
    void notificationFailureNeverBreaksOrderCreation() {
        doThrow(new IllegalStateException("insertion de notification volontairement cassée"))
                .when(staffNotificationService).createOrderPlacedNotifications(anyLong());

        Order created = assertDoesNotThrow(() -> orderService.createOrder(
                request(CheckoutPaymentMode.ONLINE, FulfillmentMode.HOME_DELIVERY), CLIENT_ID));

        assertNotNull(created, "la commande doit être retournée malgré l'échec de la notification");
        assertEquals(SAVED_ORDER_ID, created.getOrderId());
        assertEquals(OrderStatus.RECEIVED, created.getStatus());
        // La commande a bien été enregistrée : l'échec est survenu APRÈS, sans rien défaire.
        verify(orderRepository).save(any(Order.class));
    }

    @Test
    @DisplayName("Une commande refusée par une règle métier ne notifie personne")
    void rejectedOrderNotifiesNobody() {
        // HOME_DELIVERY + CASH_ON_SITE est interdit : la commande n'est jamais enregistrée.
        ResponseStatusException error = org.junit.jupiter.api.Assertions.assertThrows(
                ResponseStatusException.class,
                () -> orderService.createOrder(
                        request(CheckoutPaymentMode.CASH_ON_SITE, FulfillmentMode.HOME_DELIVERY), CLIENT_ID));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(staffNotificationService);
    }
}
