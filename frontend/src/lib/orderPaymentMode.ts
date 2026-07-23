import type { TFunction } from "i18next";
import type { OrderDto } from "@/types";

/** Effective payment mode shown to users: card online, on-site cash, on-site terminal, or not yet paid. */
export type OrderPaymentMode = "ONLINE" | "CASH" | "POS_TERMINAL" | "UNPAID";

/**
 * Derives the payment mode from what the order DTO already carries.
 * Prefers the effective `paymentMethod` of a settled payment; otherwise falls back to the intended
 * `checkoutPaymentMode` for paid/refunded orders, and reports UNPAID when nothing has settled.
 */
export function orderPaymentMode(order: OrderDto): OrderPaymentMode {
  const method = (order.paymentMethod ?? "").toUpperCase();
  if (method === "CASH") return "CASH";
  if (method === "POS_TERMINAL") return "POS_TERMINAL";
  if (method === "CARD") return "ONLINE";

  const ps = (order.paymentStatus ?? "").toUpperCase();
  if (ps === "SUCCEEDED" || ps === "REFUNDED") {
    const mode = (order.checkoutPaymentMode ?? "").toUpperCase();
    return mode === "CASH_ON_SITE" ? "CASH" : "ONLINE";
  }
  return "UNPAID";
}

/** Translated label for the order's payment mode (`paymentMode.*` namespace). */
export function orderPaymentModeLabel(t: TFunction, order: OrderDto): string {
  return String(t(`paymentMode.${orderPaymentMode(order)}`));
}
