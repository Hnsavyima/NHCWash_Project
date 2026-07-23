package com.nhcwash.backend.services;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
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
import com.nhcwash.backend.models.enumerations.PricingUnit;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.PaymentRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.UserRepository;

/**
 * Phase 3c: Express is an add-on — an order whose only item is Express is rejected (400); Express
 * alongside a regular service is accepted.
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceExpressTest {

    @Mock private OrderRepository orderRepository;
    @Mock private ServiceRepository serviceRepository;
    @Mock private UserRepository userRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private StripeService stripeService;
    @Mock private PaymentService paymentService;
    @Mock private NotificationService notificationService;
    @Mock private MailService mailService;
    @Mock private GlobalSettingsService globalSettingsService;

    @InjectMocks private OrderService orderService;

    private static final long CLIENT_ID = 7L;
    private static final long EXPRESS_ID = 100L;
    private static final long CHEMISE_ID = 200L;

    private static Service service(Long id, String name, String systemCode, PricingUnit unit) {
        Service s = new Service();
        s.setServiceId(id);
        s.setName(name);
        s.setSystemCode(systemCode);
        s.setPricingUnit(unit);
        s.setBasePrice(new BigDecimal("5.00"));
        return s;
    }

    @BeforeEach
    void setUp() {
        User client = new User();
        client.setUserId(CLIENT_ID);
        client.setEmail("client@example.com");
        lenient().when(userRepository.findById(CLIENT_ID)).thenReturn(java.util.Optional.of(client));

        lenient().when(serviceRepository.findById(EXPRESS_ID))
                .thenReturn(java.util.Optional.of(service(EXPRESS_ID, "Option Express 24h", "EXPRESS_24H", PricingUnit.FLAT)));
        lenient().when(serviceRepository.findById(CHEMISE_ID))
                .thenReturn(java.util.Optional.of(service(CHEMISE_ID, "Chemise lavée et repassée", null, PricingUnit.PER_ITEM)));

        // Economics disabled → no minimum / no fee interference.
        GlobalSettings settings = new GlobalSettings();
        lenient().when(globalSettingsService.getSettingsEntity()).thenReturn(settings);
        lenient().when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static ItemRequestDTO item(Long serviceId) {
        ItemRequestDTO i = new ItemRequestDTO();
        i.setServiceId(serviceId);
        i.setQuantity(1);
        return i;
    }

    private static OrderRequestDTO order(ItemRequestDTO... items) {
        OrderRequestDTO dto = new OrderRequestDTO();
        dto.setItems(List.of(items));
        dto.setImmediateExecutionConsent(true);
        return dto;
    }

    @Test
    void expressOnlyOrderIsRejected() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> orderService.createOrder(order(item(EXPRESS_ID)), CLIENT_ID));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("L'option Express doit accompagner au moins un service.", ex.getReason());
    }

    @Test
    void expressWithRegularServiceIsAccepted() {
        assertDoesNotThrow(() -> orderService.createOrder(order(item(CHEMISE_ID), item(EXPRESS_ID)), CLIENT_ID));
    }
}
