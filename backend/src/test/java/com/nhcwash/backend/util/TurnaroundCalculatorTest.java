package com.nhcwash.backend.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.OrderItem;
import com.nhcwash.backend.models.entities.Service;

/**
 * Phase 3b business rule: flat 48h, 24h iff the cart contains the Express service (systemCode EXPRESS_24H).
 * Fixtures mirror the frontend turnaround.test.ts exactly:
 * empty → 48, no-express → 48, express-only → 24, express+couette → 24.
 */
class TurnaroundCalculatorTest {

    private static Service svc(String systemCode) {
        Service s = new Service();
        s.setSystemCode(systemCode);
        s.setEstimatedDelayHours(999); // proves estimatedDelayHours no longer affects scheduling
        return s;
    }

    private static Order orderWith(Service... services) {
        Order o = new Order();
        Set<OrderItem> items = new LinkedHashSet<>();
        for (Service s : services) {
            OrderItem it = new OrderItem();
            it.setService(s);
            items.add(it);
        }
        o.setItems(items);
        return o;
    }

    @Test
    void emptyCartIs48() {
        assertEquals(48, TurnaroundCalculator.computeTurnaroundHours(orderWith()));
    }

    @Test
    void noExpressIs48() {
        // A slow item (formerly 96h) no longer matters — flat 48h.
        assertEquals(48, TurnaroundCalculator.computeTurnaroundHours(orderWith(svc(null), svc(null))));
    }

    @Test
    void expressOnlyIs24() {
        assertEquals(24, TurnaroundCalculator.computeTurnaroundHours(orderWith(svc(TurnaroundCalculator.EXPRESS_SYSTEM_CODE))));
    }

    @Test
    void expressPlusCouetteIs24() {
        assertEquals(24, TurnaroundCalculator.computeTurnaroundHours(
                orderWith(svc(TurnaroundCalculator.EXPRESS_SYSTEM_CODE), svc(null))));
    }

    @Test
    void deliveryFeeAloneIs48() {
        // The hidden delivery-fee line is not Express and must not reduce the turnaround.
        assertEquals(48, TurnaroundCalculator.computeTurnaroundHours(orderWith(svc("DELIVERY_FEE"))));
    }

    @Test
    void nullOrderIs48() {
        assertEquals(48, TurnaroundCalculator.computeTurnaroundHours(null));
    }
}
