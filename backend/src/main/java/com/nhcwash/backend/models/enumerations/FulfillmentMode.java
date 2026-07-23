package com.nhcwash.backend.models.enumerations;

/**
 * How the client hands over and collects their laundry.
 * <ul>
 *   <li>{@code HOME_DELIVERY} — collected from and delivered to the client's address (delivery fee may apply);</li>
 *   <li>{@code IN_STORE} — the client drops off and picks up at the shop themselves (never charged a delivery fee;
 *       the PICKUP slot is the drop-off appointment and the DELIVERY slot is the collection appointment).</li>
 * </ul>
 */
public enum FulfillmentMode {
    HOME_DELIVERY,
    IN_STORE
}
