import type { FulfillmentMode, GlobalSettingsDto } from "@/types";

/** Just the economics-relevant slice of the settings (null = rule disabled). */
export type OrderEconomicsSettings = Pick<
  GlobalSettingsDto,
  "minimumOrderAmount" | "deliveryFee" | "freeDeliveryThreshold"
>;

export interface OrderEconomics {
  /** Sum of the client item lines (excludes the delivery fee). */
  itemsSubtotal: number;
  /** Whether a delivery fee is charged for this cart. */
  feeApplies: boolean;
  /** Fee amount added (0 when it does not apply). */
  feeAmount: number;
  /** True when a configured free-delivery threshold has been reached (fee waived). */
  freeDeliveryReached: boolean;
  /** itemsSubtotal + feeAmount — must match what Stripe will charge to the cent. */
  grandTotal: number;
  /** True when a configured minimum-order amount is not met. */
  belowMinimum: boolean;
  /** Amount still needed to reach the minimum (0 when met or rule disabled). */
  missingForMinimum: number;
}

/**
 * UX mirror of the backend `OrderService.createOrder` economics — the server stays authoritative.
 * Each rule is disabled when its setting is null.
 */
export function computeOrderEconomics(
  itemsSubtotal: number,
  settings: OrderEconomicsSettings | null | undefined,
  fulfillmentMode: FulfillmentMode = "HOME_DELIVERY",
): OrderEconomics {
  const minimumOrderAmount = settings?.minimumOrderAmount ?? null;
  const deliveryFee = settings?.deliveryFee ?? null;
  const freeDeliveryThreshold = settings?.freeDeliveryThreshold ?? null;

  // The delivery fee only exists for HOME_DELIVERY — IN_STORE (drop-off/pick-up) is never charged.
  const homeDelivery = fulfillmentMode === "HOME_DELIVERY";
  const feeApplies =
    homeDelivery &&
    deliveryFee != null &&
    deliveryFee > 0 &&
    (freeDeliveryThreshold == null || itemsSubtotal < freeDeliveryThreshold);
  const feeAmount = feeApplies ? deliveryFee : 0;

  const freeDeliveryReached =
    homeDelivery &&
    deliveryFee != null &&
    deliveryFee > 0 &&
    freeDeliveryThreshold != null &&
    itemsSubtotal >= freeDeliveryThreshold;

  const belowMinimum = minimumOrderAmount != null && itemsSubtotal < minimumOrderAmount;
  const missingForMinimum = belowMinimum ? minimumOrderAmount - itemsSubtotal : 0;

  return {
    itemsSubtotal,
    feeApplies,
    feeAmount,
    freeDeliveryReached,
    grandTotal: itemsSubtotal + feeAmount,
    belowMinimum,
    missingForMinimum,
  };
}
