package com.nhcwash.backend.services;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.nhcwash.backend.models.entities.Invoice;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.Payment;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.PaymentMethod;
import com.nhcwash.backend.models.enumerations.PaymentStatus;
import com.nhcwash.backend.repositories.InvoiceRepository;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.PaymentRepository;
import com.stripe.model.checkout.Session;

class PaymentServiceReceiptTest {

    private static final Long ORDER_ID = 1L;
    private static final Long USER_ID = 7L;
    private static final String SESSION_ID = "sess_1";

    private OrderRepository orderRepository;
    private PaymentRepository paymentRepository;
    private InvoiceRepository invoiceRepository;
    private InvoiceService invoiceService;
    private MailService mailService;
    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        invoiceRepository = mock(InvoiceRepository.class);
        invoiceService = mock(InvoiceService.class);
        mailService = mock(MailService.class);
        paymentService = new PaymentService(
                orderRepository, paymentRepository, invoiceRepository, invoiceService, mailService);
    }

    private Order newOnlineOrder() {
        User client = new User();
        client.setUserId(USER_ID);
        client.setEmail("client@test.be");
        Order order = new Order();
        order.setOrderId(ORDER_ID);
        order.setClient(client);
        order.setStatus(OrderStatus.RECEIVED);
        order.setFinalTotal(new BigDecimal("20.00"));
        order.setStatusHistory(new ArrayList<>());
        return order;
    }

    private Session paidSession() {
        Session session = mock(Session.class);
        when(session.getClientReferenceId()).thenReturn(String.valueOf(ORDER_ID));
        when(session.getPaymentStatus()).thenReturn("paid");
        when(session.getAmountTotal()).thenReturn(2000L); // 20.00 EUR in cents
        when(session.getCurrency()).thenReturn("eur");
        when(session.getId()).thenReturn("cs_test_1");
        return session;
    }

    @Test
    void sendsExactlyOneReceiptAcrossConfirmAndWebhookForTheSameOrder() {
        Order order = newOnlineOrder();
        when(orderRepository.findWithDetailsById(ORDER_ID)).thenReturn(Optional.of(order));
        // No payment yet on the two checks of the first (confirm) fulfillment, then present for the webhook retry.
        when(paymentRepository.existsByOrder_OrderIdAndStatus(ORDER_ID, PaymentStatus.SUCCEEDED))
                .thenReturn(false, false, true);
        when(paymentRepository.findFirstByOrder_OrderIdAndStatus(ORDER_ID, PaymentStatus.SUCCEEDED))
                .thenReturn(Optional.of(new Payment()));
        when(invoiceRepository.findByOrder_OrderId(ORDER_ID)).thenReturn(Optional.of(new Invoice()));
        when(invoiceService.createInvoiceForOrder(order)).thenReturn(new Invoice());

        // Build the instance mock BEFORE opening the static scope (stubbing an instance inside an
        // active mockStatic scope trips Mockito's UnfinishedStubbing detection).
        Session session = paidSession();
        try (MockedStatic<Session> stripe = mockStatic(Session.class)) {
            stripe.when(() -> Session.retrieve(SESSION_ID)).thenReturn(session);

            paymentService.confirmStripeCheckout(ORDER_ID, USER_ID, SESSION_ID); // browser return
            paymentService.confirmStripeCheckoutFromWebhook(ORDER_ID, SESSION_ID); // Stripe webhook, same order
        }

        // Exactly one receipt despite both confirmation paths firing for the same order.
        verify(mailService, times(1)).sendPaymentReceipt(ORDER_ID);
    }

    @Test
    void sendsExactlyOneReceiptForOnsitePaymentAndNoneOnIdempotentRetry() {
        Order order = newOnlineOrder();
        when(orderRepository.findWithDetailsById(ORDER_ID)).thenReturn(Optional.of(order));
        when(paymentRepository.existsByOrder_OrderIdAndStatus(ORDER_ID, PaymentStatus.SUCCEEDED))
                .thenReturn(false, true);
        when(paymentRepository.findFirstByOrder_OrderIdAndStatus(ORDER_ID, PaymentStatus.SUCCEEDED))
                .thenReturn(Optional.of(new Payment()));
        when(invoiceService.findOrCreateInvoiceForOrder(order)).thenReturn(new Invoice());

        paymentService.recordOnsiteManualPayment(ORDER_ID, PaymentMethod.CASH); // staff records cash
        paymentService.recordOnsiteManualPayment(ORDER_ID, PaymentMethod.CASH); // idempotent retry

        verify(mailService, times(1)).sendPaymentReceipt(ORDER_ID);
    }

    @Test
    void doesNotSendReceiptWhenOrderAlreadyPaidBeforeFulfillment() {
        Order order = newOnlineOrder();
        when(orderRepository.findWithDetailsById(ORDER_ID)).thenReturn(Optional.of(order));
        // A succeeded payment already exists → the very first check short-circuits, no new fulfillment.
        when(paymentRepository.existsByOrder_OrderIdAndStatus(ORDER_ID, PaymentStatus.SUCCEEDED)).thenReturn(true);
        when(paymentRepository.findFirstByOrder_OrderIdAndStatus(ORDER_ID, PaymentStatus.SUCCEEDED))
                .thenReturn(Optional.of(new Payment()));
        when(invoiceRepository.findByOrder_OrderId(ORDER_ID)).thenReturn(Optional.of(new Invoice()));

        Session session = paidSession();
        try (MockedStatic<Session> stripe = mockStatic(Session.class)) {
            stripe.when(() -> Session.retrieve(SESSION_ID)).thenReturn(session);
            paymentService.confirmStripeCheckout(ORDER_ID, USER_ID, SESSION_ID);
        }

        verify(mailService, never()).sendPaymentReceipt(eq(ORDER_ID));
    }
}
