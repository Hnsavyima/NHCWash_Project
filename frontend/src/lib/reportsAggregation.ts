import type { OrderDto, PaymentDto } from "@/types";

/** Inclusive date range, both bounds as local `yyyy-mm-dd` strings. */
export interface ReportRange {
  from: string;
  to: string;
}

/** Local calendar day (`yyyy-mm-dd`) of an ISO timestamp, or null when absent/unparseable. */
export function localDay(iso: string | null | undefined): string | null {
  if (!iso) return null;
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return null;
  return fmtLocalDay(d);
}

/** `yyyy-mm-dd` from a Date's local components. */
export function fmtLocalDay(d: Date): string {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const day = String(d.getDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

/** Whether an ISO timestamp's local day falls within [from, to] inclusive. */
export function isInRange(iso: string | null | undefined, from: string, to: string): boolean {
  const day = localDay(iso);
  if (!day) return false;
  return day >= from && day <= to;
}

/** True when the range is well-formed (from ≤ to). */
export function isValidRange(from: string, to: string): boolean {
  return !!from && !!to && from <= to;
}

export function parsePaymentAmount(p: PaymentDto): number {
  const a = p.amount as unknown;
  if (typeof a === "number" && Number.isFinite(a)) return a;
  const n = parseFloat(String(a));
  return Number.isFinite(n) ? n : 0;
}

/** Revenue = SUCCEEDED payments (by paidAt ?? createdAt) whose day is in range. Formula unchanged; only windowed. */
export function sumRevenueInRange(payments: PaymentDto[], from: string, to: string): number {
  let rev = 0;
  for (const p of payments) {
    if ((p.status || "").toUpperCase() !== "SUCCEEDED") continue;
    if (!isInRange(p.paidAt ?? p.createdAt, from, to)) continue;
    rev += parsePaymentAmount(p);
  }
  return rev;
}

/** DELIVERED orders created within the range. */
export function countDeliveredInRange(orders: OrderDto[], from: string, to: string): number {
  return orders.filter((o) => o.status === "DELIVERED" && isInRange(o.createdAt, from, to)).length;
}

/**
 * Immutable French snapshot names of synthetic/system order lines (not purchased services).
 * The order-item DTO carries no systemCode, but its {@code serviceName} snapshot is a stable French name.
 */
const SYSTEM_SERVICE_SNAPSHOT_NAMES = new Set(["frais de livraison"]);

/** True when an order line is a synthetic system line (e.g. the DELIVERY_FEE line), not a real service. */
export function isSystemServiceLine(item: OrderItemDto): boolean {
  return SYSTEM_SERVICE_SNAPSHOT_NAMES.has((item.serviceName ?? "").trim().toLowerCase());
}

/**
 * Quantity totals per resolved service name, over orders created within the range, sorted desc.
 * Pass {excludeSystem:true} to drop synthetic system lines (delivery fee) — used by the services chart only.
 */
export function popularServicesInRange(
  orders: OrderDto[],
  from: string,
  to: string,
  fallbackName: string,
  opts: { excludeSystem?: boolean } = {},
): { rawName: string; qty: number }[] {
  const excludeSystem = opts.excludeSystem ?? false;
  const counts = new Map<string, number>();
  for (const o of orders) {
    if (!isInRange(o.createdAt, from, to)) continue;
    for (const it of o.items) {
      if (excludeSystem && isSystemServiceLine(it)) continue;
      const name = it.resolvedServiceName || it.serviceName || fallbackName;
      counts.set(name, (counts.get(name) ?? 0) + (it.quantity || 0));
    }
  }
  return [...counts.entries()]
    .map(([rawName, qty]) => ({ rawName, qty }))
    .sort((a, b) => b.qty - a.qty);
}

export interface RankedService {
  rawName: string;
  qty: number;
  isOthers?: boolean;
}

/**
 * Keeps the top {@code topN} services by quantity and groups the remainder into a single "Others" entry,
 * but only when there are MORE than {@code groupWhenMoreThan} services (boundary: exactly 7 → unchanged;
 * 8 → grouped). Input is assumed sorted by qty desc. The "Others" entry is flagged and placed last.
 */
export function groupTopServices(
  entries: { rawName: string; qty: number }[],
  othersLabel: string,
  topN = 6,
  groupWhenMoreThan = 7,
): RankedService[] {
  if (entries.length <= groupWhenMoreThan) {
    return entries.map((e) => ({ rawName: e.rawName, qty: e.qty }));
  }
  const top = entries.slice(0, topN).map((e) => ({ rawName: e.rawName, qty: e.qty }));
  const othersQty = entries.slice(topN).reduce((a, b) => a + b.qty, 0);
  return [...top, { rawName: othersLabel, qty: othersQty, isOthers: true }];
}

export type Granularity = "day" | "month";

/** Inclusive day span of a range. */
export function daysInclusive(from: string, to: string): number {
  const a = new Date(`${from}T00:00:00`);
  const b = new Date(`${to}T00:00:00`);
  return Math.floor((b.getTime() - a.getTime()) / 86_400_000) + 1;
}

/** Daily buckets for short ranges (≤ 92 days), monthly beyond, so the chart adapts to the window. */
export function chooseGranularity(from: string, to: string): Granularity {
  return daysInclusive(from, to) <= 92 ? "day" : "month";
}

export interface RevenueBucket {
  /** `yyyy-mm-dd` for day granularity, `yyyy-mm` for month. */
  key: string;
  revenue: number;
}

/** Contiguous revenue buckets spanning [from, to] (empty ones included) using SUCCEEDED payments. */
export function revenueBuckets(
  payments: PaymentDto[],
  from: string,
  to: string,
): { granularity: Granularity; buckets: RevenueBucket[] } {
  const granularity = chooseGranularity(from, to);
  const order: string[] = [];
  const index = new Map<string, number>();

  const start = new Date(`${from}T00:00:00`);
  const end = new Date(`${to}T00:00:00`);
  const cursor = new Date(start);
  while (cursor <= end) {
    const key =
      granularity === "day"
        ? fmtLocalDay(cursor)
        : `${cursor.getFullYear()}-${String(cursor.getMonth() + 1).padStart(2, "0")}`;
    if (!index.has(key)) {
      index.set(key, order.length);
      order.push(key);
    }
    if (granularity === "day") {
      cursor.setDate(cursor.getDate() + 1);
    } else {
      cursor.setMonth(cursor.getMonth() + 1, 1);
    }
  }

  const buckets: RevenueBucket[] = order.map((key) => ({ key, revenue: 0 }));
  for (const p of payments) {
    if ((p.status || "").toUpperCase() !== "SUCCEEDED") continue;
    const day = localDay(p.paidAt ?? p.createdAt);
    if (!day || day < from || day > to) continue;
    const key = granularity === "day" ? day : day.slice(0, 7);
    const idx = index.get(key);
    if (idx == null) continue;
    buckets[idx].revenue += parsePaymentAmount(p);
  }
  return { granularity, buckets };
}
