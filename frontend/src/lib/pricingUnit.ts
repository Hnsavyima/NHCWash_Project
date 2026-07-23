import type { TFunction } from "i18next";
import type { PricingUnit, ServiceDto } from "@/types";

/** Effective billing unit, defaulting to PER_ITEM when the backend omits it. */
export function serviceUnit(s: Pick<ServiceDto, "pricingUnit">): PricingUnit {
  return s.pricingUnit ?? "PER_ITEM";
}

/**
 * Price suffix for a unit: PER_KG → "/ kg", PER_ITEM → "/ pièce", FLAT → "" (no suffix).
 * Returns the already-spaced, translated label (empty string for FLAT).
 */
export function priceUnitSuffix(t: TFunction, unit: PricingUnit): string {
  if (unit === "PER_KG") return String(t("units.perKg"));
  if (unit === "FLAT") return "";
  return String(t("units.perItem"));
}

/**
 * Minimum-quantity label for a service card, e.g. "min. 6 kg" / "min. 6 pièces".
 * Returns null when there is no minimum (or for FLAT services).
 */
export function minQuantityLabel(
  t: TFunction,
  unit: PricingUnit,
  minQuantity: number | null | undefined,
): string | null {
  if (unit === "FLAT") return null;
  if (minQuantity == null || minQuantity <= 0) return null;
  const key = unit === "PER_KG" ? "units.minKg" : "units.minItem";
  return String(t(key, { count: minQuantity }));
}

/**
 * Quantity a service starts at (and cannot go below) in the order tunnel.
 * FLAT is always 1; otherwise the service minimum, defaulting to 1.
 */
export function effectiveMinQuantity(s: Pick<ServiceDto, "pricingUnit" | "minQuantity">): number {
  if (serviceUnit(s) === "FLAT") return 1;
  const min = s.minQuantity;
  return min != null && min > 0 ? min : 1;
}

/** Short unit word for the quantity stepper, e.g. "kg" for PER_KG (empty for pieces/flat). */
export function quantityUnitSuffix(t: TFunction, unit: PricingUnit): string {
  return unit === "PER_KG" ? String(t("units.kg")) : "";
}

/**
 * Estimated-turnaround label for a service card, e.g. "Délai : 48 h".
 * Returns null when the service has no positive delay (so nothing is rendered).
 */
export function serviceDelayLabel(
  t: TFunction,
  estimatedDelayHours: number | null | undefined,
): string | null {
  if (estimatedDelayHours == null || estimatedDelayHours <= 0) return null;
  return String(t("units.delay", { hours: estimatedDelayHours }));
}
