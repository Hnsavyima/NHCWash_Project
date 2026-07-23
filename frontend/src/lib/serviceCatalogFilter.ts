import { serviceUnitPrice, type PricingUnit, type ServiceDto } from "@/types";
import { serviceUnit } from "@/lib/pricingUnit";

/** Catalogue type filter: "ALL" or a concrete billing unit. */
export type CatalogUnitFilter = "ALL" | PricingUnit;

export interface CatalogFilterCriteria {
  /** Free-text keyword matched (case-insensitive) against name + description. */
  query?: string;
  /** Billing-unit filter; FLAT groups the flat-rate "options" (e.g. Express). */
  unit?: CatalogUnitFilter;
  /** Inclusive maximum unit price; null/undefined = no price ceiling. */
  maxPrice?: number | null;
}

/**
 * Pure client-side catalogue filter combining keyword + type + price with AND semantics.
 * name/description are assumed already resolved to the active language server-side (?lang).
 */
export function filterCatalogServices(
  services: ServiceDto[],
  criteria: CatalogFilterCriteria,
): ServiceDto[] {
  const q = (criteria.query ?? "").toLowerCase().trim();
  const unit = criteria.unit ?? "ALL";
  const maxPrice = criteria.maxPrice ?? null;

  return services.filter((s) => {
    if (q) {
      const name = (s.name ?? "").toLowerCase();
      const desc = (s.description ?? "").toLowerCase();
      if (!name.includes(q) && !desc.includes(q)) return false;
    }
    if (unit !== "ALL" && serviceUnit(s) !== unit) return false;
    if (maxPrice != null && serviceUnitPrice(s) > maxPrice) return false;
    return true;
  });
}
