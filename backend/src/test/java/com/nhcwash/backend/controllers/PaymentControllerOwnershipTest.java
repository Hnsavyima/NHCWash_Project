package com.nhcwash.backend.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.CheckoutSessionUrlDto;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.CheckoutPaymentMode;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.PaymentStatus;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.PaymentRepository;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.PaymentService;
import com.nhcwash.backend.services.StripeService;

/**
 * Regression cover for the Stripe-checkout endpoint's ownership + error behaviour (POST /api/payments/order/{id}).
 *
 * The reported "403" was NOT an ownership/role denial: it was the real controller error (e.g. Stripe 503) being
 * masked as an empty-body 403 by an unpermitted /error dispatch (fixed in WebSecurityConfig). These tests pin the
 * two invariants that must survive that fix: a client may start checkout for their OWN order (and the real error
 * surfaces, not a 403), while a client may NOT start checkout for another client's order (403 preserved).
 */
@ExtendWith(MockitoExtension.class)
class PaymentControllerOwnershipTest {

    @Mock private PaymentService paymentService;
    @Mock private StripeService stripeService;
    @Mock private UserRepository userRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private DtoConverter dtoConverter;

    @InjectMocks private PaymentController controller;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(email, null, List.of()));
    }

    private static User user(long id, String email) {
        User u = new User();
        u.setUserId(id);
        u.setEmail(email);
        return u;
    }

    private static Order onlineOrderOwnedBy(User owner) {
        Order o = new Order();
        o.setClient(owner);
        o.setStatus(OrderStatus.RECEIVED);
        o.setCheckoutPaymentMode(CheckoutPaymentMode.ONLINE);
        return o;
    }

    @Test
    void clientStartingCheckoutForOwnOrder_getsStripeUrl() {
        User client = user(1L, "client@nhcwash.test");
        authenticateAs(client.getEmail());
        when(userRepository.findByEmail(client.getEmail())).thenReturn(Optional.of(client));
        when(orderRepository.findWithDetailsById(64L)).thenReturn(Optional.of(onlineOrderOwnedBy(client)));
        when(paymentRepository.existsByOrder_OrderIdAndStatus(64L, PaymentStatus.SUCCEEDED)).thenReturn(false);
        when(stripeService.createCheckoutSession(any(Order.class), any())).thenReturn("https://checkout.stripe.test/s/abc");

        ResponseEntity<CheckoutSessionUrlDto> res = controller.createCheckoutSession(64L);

        assertThat(res.getStatusCode().value()).isEqualTo(200);
        assertThat(res.getBody()).isNotNull();
        assertThat(res.getBody().url()).isEqualTo("https://checkout.stripe.test/s/abc");
    }

    @Test
    void clientStartingCheckoutForOwnOrder_whenStripeUnavailable_surfacesRealErrorNotMasked() {
        User client = user(1L, "client@nhcwash.test");
        authenticateAs(client.getEmail());
        when(userRepository.findByEmail(client.getEmail())).thenReturn(Optional.of(client));
        when(orderRepository.findWithDetailsById(64L)).thenReturn(Optional.of(onlineOrderOwnedBy(client)));
        when(paymentRepository.existsByOrder_OrderIdAndStatus(64L, PaymentStatus.SUCCEEDED)).thenReturn(false);
        when(stripeService.createCheckoutSession(any(Order.class), any())).thenThrow(
                new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Paiement en ligne indisponible : clé Stripe non configurée"));

        // The real status is 503 — it must NOT be an ownership 403. (The empty-body 403 the user saw was the
        // security layer masking this exact exception; the WebSecurityConfig ERROR-dispatch permit lets it through.)
        assertThatThrownBy(() -> controller.createCheckoutSession(64L))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(503));
    }

    @Test
    void clientStartingCheckoutForAnotherClientsOrder_isRejected403() {
        User client = user(1L, "client@nhcwash.test");
        User otherOwner = user(2L, "other@nhcwash.test");
        authenticateAs(client.getEmail());
        when(userRepository.findByEmail(client.getEmail())).thenReturn(Optional.of(client));
        when(orderRepository.findWithDetailsById(64L)).thenReturn(Optional.of(onlineOrderOwnedBy(otherOwner)));

        assertThatThrownBy(() -> controller.createCheckoutSession(64L))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(403));
    }
}
