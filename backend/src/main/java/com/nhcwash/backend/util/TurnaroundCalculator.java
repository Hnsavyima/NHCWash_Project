package com.nhcwash.backend.util;

import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.OrderItem;
import com.nhcwash.backend.models.entities.Service;

/**
 * Pickup→delivery (or dépôt→retrait) turnaround — owner's business rule (Phase 3b):
 * a flat {@value #DEFAULT_TURNAROUND_HOURS}h for every order, reduced to {@value #EXPRESS_TURNAROUND_HOURS}h
 * whenever the cart contains the "Option Express 24h" service, regardless of the other items.
 *
 * <p>Express is identified robustly by its stable {@link #EXPRESS_SYSTEM_CODE} identifier (never by name).
 * {@code estimatedDelayHours} no longer plays any scheduling role — it is purely informational.
 */
public final class TurnaroundCalculator {

    public static final int DEFAULT_TURNAROUND_HOURS = 48;
    public static final int EXPRESS_TURNAROUND_HOURS = 24;
    /** Stable identifier for the Express service (a normal, purchasable catalogue service — not a hidden one). */
    public static final String EXPRESS_SYSTEM_CODE = "EXPRESS_24H";

    private TurnaroundCalculator() {
    }

    public static int computeTurnaroundHours(Order order) {
        if (order == null || order.getItems() == null) {
            return DEFAULT_TURNAROUND_HOURS;
        }
        for (OrderItem item : order.getItems()) {
            Service svc = item.getService();
            if (svc != null && EXPRESS_SYSTEM_CODE.equals(svc.getSystemCode())) {
                return EXPRESS_TURNAROUND_HOURS;
            }
        }
        return DEFAULT_TURNAROUND_HOURS;
    }
}
