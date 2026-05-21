/**
 * Order lifecycle values (aligned with backend {@code OrderStatus}).
 * Display order for filters and row dropdowns.
 */
export const STAFF_ORDER_STATUS_SEQUENCE = [
  "PENDING",
  "RECEIVED",
  "PAID",
  "PROCESSING",
  "READY",
  "DELIVERED",
  "CANCELLED",
] as const;

export type StaffOrderStatusCode = (typeof STAFF_ORDER_STATUS_SEQUENCE)[number];

/**
 * Allowed staff transitions — must stay aligned with {@code OrderService#isStaffStatusTransitionAllowed}.
 */
export const STAFF_STATUS_TRANSITIONS: Record<string, readonly string[]> = {
  PENDING: ["RECEIVED", "PROCESSING", "CANCELLED"],
  RECEIVED: ["PAID", "PROCESSING", "CANCELLED"],
  PAID: ["PROCESSING", "CANCELLED"],
  PROCESSING: ["READY", "CANCELLED"],
  READY: ["DELIVERED", "CANCELLED"],
  DELIVERED: [],
  CANCELLED: [],
};

/** Values the row status select may set (current + allowed next states). */
export function staffStatusAllowedValues(current: string): string[] {
  if (current === "DELIVERED" || current === "CANCELLED") {
    return [current];
  }
  const next = STAFF_STATUS_TRANSITIONS[current] ?? [];
  return [current, ...next].filter((v, i, arr) => arr.indexOf(v) === i);
}

/** Full status list for UI: each lifecycle status marked allowed or not from {@code current}. */
export function staffRowStatusOptions(current: string): { code: string; disabled: boolean }[] {
  const allowed = new Set(staffStatusAllowedValues(current));
  return STAFF_ORDER_STATUS_SEQUENCE.map((code) => ({
    code,
    disabled: !allowed.has(code),
  }));
}

/** Special filter value: payment refunded (not an {@code OrderStatus}). */
export const PAYMENT_STATUS_FILTER_REFUNDED = "REFUNDED" as const;

/**
 * Dashboard “Recent orders” tabs: fulfillment only (no {@code PAID} tab — wording overlaps payment;
 * no payment filters). {@code PAID} orders still appear under “All” and show {@code fulfillmentStatus.PAID}.
 */
export const DASHBOARD_FULFILLMENT_TAB_SEQUENCE = [
  "PENDING",
  "RECEIVED",
  "PROCESSING",
  "READY",
  "DELIVERED",
  "CANCELLED",
] as const;
