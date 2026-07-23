package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nhcwash.backend.models.dtos.ItemRequestDTO;
import com.nhcwash.backend.models.dtos.OrderRequestDTO;
import com.nhcwash.backend.models.entities.GlobalSettings;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.CheckoutPaymentMode;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.PaymentRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.UserRepository;

/**
 * Fix E persistence: {@link OrderService#createOrder} records the withdrawal consent on the order it
 * saves. Runs the real service code with mocked repositories and captures the persisted entity.
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceConsentTest {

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

    @Test
    void persistsImmediateExecutionConsentTrueOnCreate() {
        User client = new User();
        client.setEmail("client@nhcwash.test");
        when(userRepository.findById(1L)).thenReturn(Optional.of(client));

        com.nhcwash.backend.models.entities.Service svc = new com.nhcwash.backend.models.entities.Service();
        svc.setServiceId(10L);
        svc.setName("Chemise");
        svc.setBasePrice(new BigDecimal("5.00"));
        when(serviceRepository.findById(10L)).thenReturn(Optional.of(svc));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        // Empty settings → no minimum-order / delivery-fee rule interferes with the consent assertion.
        when(globalSettingsService.getSettingsEntity()).thenReturn(new GlobalSettings());

        ItemRequestDTO item = new ItemRequestDTO();
        item.setServiceId(10L);
        item.setQuantity(2);

        OrderRequestDTO dto = new OrderRequestDTO();
        dto.setItems(List.of(item));
        dto.setCheckoutPaymentMode(CheckoutPaymentMode.ONLINE);
        dto.setImmediateExecutionConsent(true);

        Order saved = orderService.createOrder(dto, 1L);

        assertThat(saved.isImmediateExecutionConsent()).isTrue();
    }
}
