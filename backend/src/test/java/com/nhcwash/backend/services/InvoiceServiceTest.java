package com.nhcwash.backend.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.nhcwash.backend.models.entities.Invoice;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.OrderItem;
import com.nhcwash.backend.models.entities.Service;
import com.nhcwash.backend.models.enumerations.PricingUnit;
import com.nhcwash.backend.repositories.InvoiceRepository;
import com.nhcwash.backend.repositories.OrderRepository;

/**
 * Décomposition de la TVA à la facturation — {@code InvoiceService#createInvoiceForOrder}.
 *
 * <p>C'était la seule arithmétique monétaire du projet sans aucun test, alors qu'elle figure sur un
 * document à valeur légale. Les prix du catalogue sont TTC : la facture reconstitue le HT et la TVA
 * <i>à partir</i> du total facturé, avec {@code subtotal = total / (1 + taux/100)} arrondi à 2 décimales
 * en HALF_UP, puis {@code TVA = total − subtotal}.
 *
 * <p>L'invariant vérifié sur chaque cas est le plus important : <b>HT + TVA == total, exactement</b>.
 * Le montant réellement débité au client n'est jamais altéré par l'arrondi ; c'est la TVA qui absorbe
 * le centime résiduel, jamais le total.
 *
 * <p>Mockito pur, aucun contexte Spring. Le taux étant injecté par {@code @Value}, il est posé
 * directement sur le champ — ce que ferait Spring au démarrage.
 */
@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

    @Mock private InvoiceRepository invoiceRepository;
    @Mock private OrderRepository orderRepository;

    @InjectMocks private InvoiceService invoiceService;

    private static final long ORDER_ID = 42L;

    @BeforeEach
    void setUp() {
        // Aucune facture existante → on passe le garde-fou d'idempotence et on crée bien la facture.
        lenient().when(invoiceRepository.findByOrder_OrderId(ORDER_ID)).thenReturn(Optional.empty());
        lenient().when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        // Taux par défaut de l'application (Belgique). Surchargé dans le test à taux personnalisé.
        setVatRate("21");
    }

    /** Pose la valeur que {@code @Value("${nhcwash.invoice.vat-rate-percent:21}")} injecterait. */
    private void setVatRate(String percent) {
        ReflectionTestUtils.setField(invoiceService, "vatRatePercent", new BigDecimal(percent));
    }

    /** Commande d'une seule ligne, dont le total TTC est exactement {@code totalTtc}. */
    private static Order orderTotalling(String totalTtc) {
        Service svc = new Service();
        svc.setServiceId(1L);
        svc.setName("Chemise lavée et repassée");
        svc.setPricingUnit(PricingUnit.PER_ITEM);

        OrderItem item = new OrderItem();
        item.setService(svc);
        item.setQuantity(1);
        item.setArticleType("Chemise lavée et repassée");
        item.setUnitPriceEstimated(new BigDecimal(totalTtc));
        item.setLineTotalEstimated(new BigDecimal(totalTtc));

        Order order = new Order();
        order.setOrderId(ORDER_ID);
        order.setCheckoutLanguage("fr");
        order.setItems(new LinkedHashSet<>(java.util.List.of(item)));
        return order;
    }

    /** Le total facturé ne doit jamais bouger : HT + TVA doit retomber exactement dessus. */
    private static void assertTotalIsPreserved(Invoice invoice) {
        assertEquals(0,
                invoice.getTotal().compareTo(invoice.getSubtotal().add(invoice.getVatAmount())),
                "HT + TVA doit être strictement égal au total TTC facturé");
    }

    @Test
    @DisplayName("21 % sur 47,00 € TTC → 38,84 € HT + 8,16 € de TVA (cas sensible à l'arrondi)")
    void decomposesRoundingSensitiveAmountAt21Percent() {
        // 47,00 / 1,21 = 38,842975… → 38,84 en HALF_UP ; la TVA absorbe le reste.
        Invoice invoice = invoiceService.createInvoiceForOrder(orderTotalling("47.00"));

        assertEquals(0, new BigDecimal("38.84").compareTo(invoice.getSubtotal()));
        assertEquals(0, new BigDecimal("8.16").compareTo(invoice.getVatAmount()));
        assertEquals(0, new BigDecimal("47.00").compareTo(invoice.getTotal()));
        assertEquals(0, new BigDecimal("21").compareTo(invoice.getVatRate()));
        assertTotalIsPreserved(invoice);
    }

    @Test
    @DisplayName("Borne basse : 0,01 € TTC → 0,01 € HT et 0,00 € de TVA, sans centime inventé")
    void handlesTheOneCentBoundary() {
        // 0,01 / 1,21 = 0,00826… → 0,01 en HALF_UP, donc une TVA nulle. Le total reste 0,01 €.
        Invoice invoice = invoiceService.createInvoiceForOrder(orderTotalling("0.01"));

        assertEquals(0, new BigDecimal("0.01").compareTo(invoice.getSubtotal()));
        assertEquals(0, BigDecimal.ZERO.compareTo(invoice.getVatAmount()));
        assertEquals(0, new BigDecimal("0.01").compareTo(invoice.getTotal()));
        assertTotalIsPreserved(invoice);
    }

    @Test
    @DisplayName("Taux personnalisé via la propriété : 6 % sur 106,00 € → 100,00 € HT + 6,00 € de TVA")
    void honoursACustomVatRateFromTheProperty() {
        // Vérifie que le taux vient bien de la propriété injectée et non plus d'une constante figée.
        setVatRate("6");

        Invoice invoice = invoiceService.createInvoiceForOrder(orderTotalling("106.00"));

        assertEquals(0, new BigDecimal("100.00").compareTo(invoice.getSubtotal()));
        assertEquals(0, new BigDecimal("6.00").compareTo(invoice.getVatAmount()));
        assertEquals(0, new BigDecimal("106.00").compareTo(invoice.getTotal()));
        // Le taux appliqué est figé sur la facture : le PDF relira cette valeur, pas la propriété courante.
        assertEquals(0, new BigDecimal("6").compareTo(invoice.getVatRate()));
        assertTotalIsPreserved(invoice);
    }

    @Test
    @DisplayName("Le taux appliqué est figé sur la facture (rétro-compatibilité des factures émises)")
    void persistsTheRateThatWasActuallyApplied() {
        Invoice atTwentyOne = invoiceService.createInvoiceForOrder(orderTotalling("121.00"));
        assertEquals(0, new BigDecimal("21").compareTo(atTwentyOne.getVatRate()));
        assertEquals(0, new BigDecimal("100.00").compareTo(atTwentyOne.getSubtotal()));

        // Changement de taux « à chaud » : les nouvelles factures suivent, les anciennes ne bougent pas.
        setVatRate("12");
        Invoice atTwelve = invoiceService.createInvoiceForOrder(orderTotalling("112.00"));

        assertEquals(0, new BigDecimal("12").compareTo(atTwelve.getVatRate()));
        assertEquals(0, new BigDecimal("100.00").compareTo(atTwelve.getSubtotal()));
        assertEquals(0, new BigDecimal("21").compareTo(atTwentyOne.getVatRate()),
                "la facture déjà créée doit conserver son taux d'origine");
    }
}
