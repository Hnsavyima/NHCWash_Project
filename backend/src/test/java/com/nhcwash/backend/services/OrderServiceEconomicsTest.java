package com.nhcwash.backend.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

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
import com.nhcwash.backend.models.entities.OrderItem;
import com.nhcwash.backend.models.entities.Service;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.FulfillmentMode;
import com.nhcwash.backend.models.enumerations.PricingUnit;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.PaymentRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.UserRepository;

/**
 * Règles économiques de la commande — {@code OrderService#createOrder} : frais de livraison et montant
 * minimum de commande. Ce sont des règles qui touchent directement à ce que le client paie ; elles
 * n'étaient couvertes par aucun test.
 *
 * <p>Le cas le plus important est le dernier : le minimum de commande se compare au sous-total des
 * <b>articles</b>, pas au total frais de livraison inclus. Les frais sont ajoutés <i>après</i> le contrôle.
 * Inverser cet ordre laisserait passer des commandes sous le minimum dès qu'elles paient la livraison —
 * ce test verrouille l'enchaînement.
 *
 * <p>Montage calqué sur {@code OrderServiceExpressTest} : Mockito pur, aucun contexte Spring.
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceEconomicsTest {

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
    private static final long CHEMISE_ID = 200L;
    private static final long FEE_ID = 999L;

    /** Code stable du service système « frais de livraison » (OrderService#DELIVERY_FEE_CODE). */
    private static final String DELIVERY_FEE_CODE = "DELIVERY_FEE";

    private static final BigDecimal CHEMISE_PRICE = new BigDecimal("5.00");
    private static final BigDecimal FEE = new BigDecimal("4.00");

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

        // La ligne de frais est résolue par systemCode, PAS par id — stub distinct de ceux des autres
        // tests du service. Sans lui, les frais seraient silencieusement ignorés (simple avertissement).
        Service fee = new Service();
        fee.setServiceId(FEE_ID);
        fee.setName("Frais de livraison");
        fee.setSystemCode(DELIVERY_FEE_CODE);
        fee.setPricingUnit(PricingUnit.FLAT);
        fee.setBasePrice(FEE);
        lenient().when(serviceRepository.findBySystemCode(DELIVERY_FEE_CODE)).thenReturn(Optional.of(fee));

        lenient().when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    // --- fabriques ----------------------------------------------------------------------------------

    private void settings(BigDecimal minimumOrder, BigDecimal deliveryFee, BigDecimal freeThreshold) {
        GlobalSettings s = new GlobalSettings();
        s.setMinimumOrderAmount(minimumOrder);
        s.setDeliveryFee(deliveryFee);
        s.setFreeDeliveryThreshold(freeThreshold);
        lenient().when(globalSettingsService.getSettingsEntity()).thenReturn(s);
    }

    private static OrderRequestDTO order(int quantity, FulfillmentMode mode) {
        ItemRequestDTO item = new ItemRequestDTO();
        item.setServiceId(CHEMISE_ID);
        item.setQuantity(quantity);

        OrderRequestDTO dto = new OrderRequestDTO();
        dto.setItems(List.of(item));
        dto.setFulfillmentMode(mode);
        dto.setImmediateExecutionConsent(true);
        return dto;
    }

    private static boolean hasFeeLine(Order order) {
        return order.getItems().stream()
                .anyMatch(i -> i.getService() != null && DELIVERY_FEE_CODE.equals(i.getService().getSystemCode()));
    }

    private static BigDecimal feeLineTotal(Order order) {
        return order.getItems().stream()
                .filter(i -> i.getService() != null && DELIVERY_FEE_CODE.equals(i.getService().getSystemCode()))
                .map(OrderItem::getLineTotalEstimated)
                .findFirst()
                .orElse(BigDecimal.ZERO);
    }

    // --- frais de livraison -------------------------------------------------------------------------

    @Test
    @DisplayName("Livraison à domicile sous le seuil : les frais sont ajoutés et inclus dans le total")
    void feeAppliedWhenHomeDeliveryBelowThreshold() {
        // 2 chemises = 10,00 € < seuil 30,00 € → frais dus.
        settings(null, FEE, new BigDecimal("30.00"));

        Order saved = orderService.createOrder(order(2, FulfillmentMode.HOME_DELIVERY), CLIENT_ID);

        assertTrue(hasFeeLine(saved), "une ligne de frais de livraison doit être présente");
        assertEquals(0, FEE.compareTo(feeLineTotal(saved)), "la ligne de frais doit valoir le tarif configuré");
        // 10,00 € d'articles + 4,00 € de frais.
        assertEquals(0, new BigDecimal("14.00").compareTo(saved.getEstimatedTotal()),
                "le total estimé doit inclure les frais");
    }

    @Test
    @DisplayName("Livraison à domicile au-dessus du seuil : livraison offerte, aucune ligne de frais")
    void feeNotAppliedWhenSubtotalReachesFreeThreshold() {
        // 8 chemises = 40,00 € >= seuil 30,00 € → livraison offerte.
        settings(null, FEE, new BigDecimal("30.00"));

        Order saved = orderService.createOrder(order(8, FulfillmentMode.HOME_DELIVERY), CLIENT_ID);

        assertFalse(hasFeeLine(saved), "aucune ligne de frais au-dessus du seuil de gratuité");
        assertEquals(0, new BigDecimal("40.00").compareTo(saved.getEstimatedTotal()));
    }

    @Test
    @DisplayName("Retrait en magasin : jamais de frais de livraison, même sous le seuil")
    void feeNeverAppliedForInStore() {
        // Même panier que le premier test (10,00 € < 30,00 €), mais remise en magasin.
        settings(null, FEE, new BigDecimal("30.00"));

        Order saved = orderService.createOrder(order(2, FulfillmentMode.IN_STORE), CLIENT_ID);

        assertFalse(hasFeeLine(saved), "IN_STORE ne doit jamais être facturé de frais de livraison");
        assertEquals(0, new BigDecimal("10.00").compareTo(saved.getEstimatedTotal()));
    }

    // --- minimum de commande ------------------------------------------------------------------------

    @Test
    @DisplayName("Sous le minimum de commande : rejet en 400 avec le montant attendu dans le message")
    void belowMinimumOrderIsRejected() {
        // 2 chemises = 10,00 € < minimum 25,00 €.
        settings(new BigDecimal("25.00"), null, null);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> orderService.createOrder(order(2, FulfillmentMode.HOME_DELIVERY), CLIENT_ID));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason() != null && ex.getReason().contains("25.00"),
                "le message doit indiquer le montant minimum, obtenu : " + ex.getReason());
    }

    @Test
    @DisplayName("Au-dessus du minimum : la commande passe")
    void atOrAboveMinimumOrderIsAccepted() {
        // 6 chemises = 30,00 € >= minimum 25,00 €.
        settings(new BigDecimal("25.00"), null, null);

        Order saved = orderService.createOrder(order(6, FulfillmentMode.HOME_DELIVERY), CLIENT_ID);

        assertEquals(0, new BigDecimal("30.00").compareTo(saved.getEstimatedTotal()));
    }

    @Test
    @DisplayName("Les frais de livraison ne comptent PAS dans la comparaison au minimum de commande")
    void deliveryFeeIsExcludedFromTheMinimumOrderComparison() {
        // Panier calibré pour que l'ordre des règles soit décisif :
        //   sous-total articles      = 4 × 5,00 = 20,00 €   → SOUS le minimum de 22,00 €
        //   sous-total + frais       = 20,00 + 4,00 = 24,00 € → AU-DESSUS du minimum
        // Si le contrôle du minimum était fait après l'ajout des frais, la commande passerait.
        // Elle doit être rejetée : le minimum porte sur les articles seuls.
        settings(new BigDecimal("22.00"), FEE, new BigDecimal("30.00"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> orderService.createOrder(order(4, FulfillmentMode.HOME_DELIVERY), CLIENT_ID),
                "le minimum doit être évalué sur le sous-total articles, avant l'ajout des frais");

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason() != null && ex.getReason().contains("22.00"));
    }
}
