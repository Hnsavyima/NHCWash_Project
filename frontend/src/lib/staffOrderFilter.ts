import { orderClientDisplayName, orderItemDisplayName, type OrderDto } from "@/types";
import { orderPaymentMode, type OrderPaymentMode } from "@/lib/orderPaymentMode";
import { PAYMENT_STATUS_FILTER_REFUNDED } from "@/constants/staffOrderStatuses";

export interface StaffOrderFilters {
  /** Free text matched against CMD reference, raw id, or client display name. */
  search?: string;
  /** "ALL", a fulfillment status, or the REFUNDED payment-status pseudo-filter. */
  status?: string;
  /** Inclusive lower bound on the order creation day (yyyy-mm-dd); null/"" = no bound. */
  dateFrom?: string | null;
  /** Inclusive upper bound on the order creation day (yyyy-mm-dd); null/"" = no bound. */
  dateTo?: string | null;
  /** "ALL" or an exact resolved service display name present on an order line. */
  serviceName?: string;
  /** "ALL" or a concrete payment mode. */
  paymentMode?: "ALL" | OrderPaymentMode;
}

export function staffOrderMatchesSearch(o: OrderDto, search: string | undefined): boolean {
  if (!search) return true;
  const needle = search.toLowerCase();
  const cmd = `CMD-${String(o.id).padStart(3, "0")}`;
  return (
    cmd.toLowerCase().includes(needle) ||
    String(o.id).includes(search) ||
    orderClientDisplayName(o).toLowerCase().includes(needle)
  );
}

/** Mirrors the original OrdersManagement status predicate (PROCESSING absorbs PAID; REFUNDED is a payment status). */
export function staffOrderMatchesStatus(o: OrderDto, status: string | undefined): boolean {
  if (!status || status === "ALL") return true;
  if (status === PAYMENT_STATUS_FILTER_REFUNDED) {
    return (o.paymentStatus ?? "").toUpperCase() === PAYMENT_STATUS_FILTER_REFUNDED;
  }
  if (status === "PROCESSING") {
    return o.status === "PROCESSING" || o.status === "PAID";
  }
  return o.status === status;
}

/** Compares the order's creation day (yyyy-mm-dd, lexicographic) against an inclusive range. */
export function staffOrderMatchesDate(
  o: OrderDto,
  from: string | null | undefined,
  to: string | null | undefined,
): boolean {
  const hasFrom = !!from;
  const hasTo = !!to;
  if (!hasFrom && !hasTo) return true;
  if (!o.createdAt) return false;
  const day = o.createdAt.slice(0, 10);
  if (hasFrom && day < (from as string)) return false;
  if (hasTo && day > (to as string)) return false;
  return true;
}

export function staffOrderMatchesService(o: OrderDto, serviceName: string | undefined): boolean {
  if (!serviceName || serviceName === "ALL") return true;
  return (o.items ?? []).some((it) => orderItemDisplayName(it) === serviceName);
}

export function staffOrderMatchesPaymentMode(
  o: OrderDto,
  mode: "ALL" | OrderPaymentMode | undefined,
): boolean {
  if (!mode || mode === "ALL") return true;
  return orderPaymentMode(o) === mode;
}

/** All predicates combined with AND semantics. */
export function staffOrderMatches(o: OrderDto, f: StaffOrderFilters): boolean {
  return (
    staffOrderMatchesSearch(o, f.search) &&
    staffOrderMatchesStatus(o, f.status) &&
    staffOrderMatchesDate(o, f.dateFrom, f.dateTo) &&
    staffOrderMatchesService(o, f.serviceName) &&
    staffOrderMatchesPaymentMode(o, f.paymentMode)
  );
}

export function filterStaffOrders(orders: OrderDto[], f: StaffOrderFilters): OrderDto[] {
  return orders.filter((o) => staffOrderMatches(o, f));
}

/** Distinct resolved service display names present across the loaded orders, sorted for a stable Select. */
export function distinctServiceNames(orders: OrderDto[]): string[] {
  const set = new Set<string>();
  for (const o of orders) {
    for (const it of o.items ?? []) {
      const name = orderItemDisplayName(it);
      if (name) set.add(name);
    }
  }
  return Array.from(set).sort((a, b) => a.localeCompare(b));
}
