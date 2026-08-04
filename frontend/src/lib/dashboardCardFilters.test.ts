import { describe, it, expect } from "vitest";
import {
  ADMIN_CARD_FILTERS,
  EMPLOYEE_CARD_FILTERS,
  ordersForCardFilter,
  parseDashboardCardFilter,
} from "./dashboardCardFilters";
import type { OrderDto, OrderItemDto } from "@/types";

const item = (name: string): OrderItemDto => ({
  serviceName: name,
  resolvedServiceName: name,
  quantity: 1,
  unitPrice: 10,
});

/** Journal de statuts minimal : seule la transition vers DELIVERED est lue par les prédicats. */
const deliveredAt = (changedAt: string) => [
  { oldStatus: "READY", newStatus: "DELIVERED", changedBy: "employee@nhcwash.test", changedAt },
];

const order = (over: Partial<OrderDto>): OrderDto => ({
  id: over.id ?? 1,
  status: over.status ?? "PENDING",
  totalPrice: over.totalPrice ?? 10,
  createdAt: over.createdAt ?? "2026-05-07T10:00:00",
  instructions: null,
  items: over.items ?? [item("Repassage")],
  paymentStatus: over.paymentStatus ?? "PENDING",
  statusHistory: over.statusHistory ?? null,
  ...over,
});

const TODAY = new Date(2026, 4, 20); // 2026-05-20, local

/** Couvre chaque statut du backend, aujourd'hui et un autre jour. */
const orders: OrderDto[] = [
  order({ id: 1, status: "PENDING", createdAt: "2026-05-20T08:00:00" }),
  order({ id: 2, status: "RECEIVED", createdAt: "2026-05-20T09:00:00" }),
  order({ id: 3, status: "PROCESSING", createdAt: "2026-05-20T10:00:00" }),
  order({ id: 4, status: "PAID", createdAt: "2026-05-20T11:00:00" }),
  order({ id: 5, status: "READY", createdAt: "2026-05-20T12:00:00" }),
  order({ id: 6, status: "DELIVERED", createdAt: "2026-05-20T13:00:00", statusHistory: deliveredAt("2026-05-20T13:30:00") }),
  order({ id: 7, status: "CANCELLED", createdAt: "2026-05-20T14:00:00" }),
  order({ id: 8, status: "PENDING", createdAt: "2026-05-02T08:00:00" }),
  order({ id: 9, status: "READY", createdAt: "2026-05-02T09:00:00" }),
  order({ id: 10, status: "DELIVERED", createdAt: "2026-05-02T10:00:00", statusHistory: deliveredAt("2026-05-02T10:30:00") }),
  order({ id: 11, status: "CANCELLED", createdAt: "2026-05-02T11:00:00" }),
  order({ id: 12, status: "RECEIVED", createdAt: null }),
  // Livrée le MOIS DERNIER : doit sortir de la fenêtre mensuelle comme de celle du jour.
  order({ id: 13, status: "DELIVERED", createdAt: "2026-04-15T09:00:00", statusHistory: deliveredAt("2026-04-15T10:00:00") }),
];

/**
 * L'invariant défendu ici : le nombre affiché sur la carte (`orders.filter(predicate).length`)
 * et le nombre de lignes listées (`ordersForCardFilter(...).length`) sont le même nombre.
 * C'est ce qui interdit le cas « la carte affiche 8, la liste montre 6 ».
 */
describe.each([
  ["admin", ADMIN_CARD_FILTERS],
  ["employee", EMPLOYEE_CARD_FILTERS],
])("%s dashboard cards: count === listed rows", (_role, filters) => {
  it.each(Object.keys(filters))("%s", (key) => {
    const cardCount = orders.filter((o) => filters[key].predicate(o, TODAY)).length;
    const listed = ordersForCardFilter(orders, filters[key], TODAY);
    expect(listed.length).toBe(cardCount);
    expect(listed.every((o) => filters[key].predicate(o, TODAY))).toBe(true);
  });
});

describe("admin predicates", () => {
  const ids = (key: string) => ordersForCardFilter(orders, ADMIN_CARD_FILTERS[key], TODAY).map((o) => o.id);

  it("orders-today keeps every status created today, and nothing else", () => {
    expect(ids("orders-today").sort((a, b) => a - b)).toEqual([1, 2, 3, 4, 5, 6, 7]);
  });
  it("pending is PENDING + RECEIVED, any date", () => {
    expect(ids("pending").sort((a, b) => a - b)).toEqual([1, 2, 8, 12]);
  });
  it("completed counts orders whose DELIVERED transition falls in the current month", () => {
    // 6 et 10 sont livrées en mai ; 13 l'a été en avril et doit être exclue.
    expect(ids("completed").sort((a, b) => a - b)).toEqual([6, 10]);
  });
});

describe("employee predicates", () => {
  const ids = (key: string) => ordersForCardFilter(orders, EMPLOYEE_CARD_FILTERS[key], TODAY).map((o) => o.id);

  it("to-process is the 5 actionable statuses, any date", () => {
    expect(ids("to-process").sort((a, b) => a - b)).toEqual([1, 2, 3, 4, 5, 8, 9, 12]);
  });
  it("pickups-today excludes cancelled orders", () => {
    expect(ids("pickups-today").sort((a, b) => a - b)).toEqual([1, 2, 3, 4, 5, 6]);
  });
  it("deliveries-today counts orders whose DELIVERED transition happened today", () => {
    // Seule 6 est livrée aujourd'hui. 5 et 9 sont READY (prêt n'est pas livré), 10 est livrée
    // plus tôt dans le mois et 13 le mois dernier.
    expect(ids("deliveries-today")).toEqual([6]);
  });
  it("ready-in-store is READY only", () => {
    expect(ids("ready-in-store").sort((a, b) => a - b)).toEqual([5, 9]);
  });
});

describe("ordersForCardFilter ordering", () => {
  it("lists the most recent first", () => {
    expect(ordersForCardFilter(orders, ADMIN_CARD_FILTERS.pending, TODAY).map((o) => o.id)).toEqual([2, 1, 8, 12]);
  });
});

describe("parseDashboardCardFilter", () => {
  it("accepts a key of its own dashboard", () => {
    expect(parseDashboardCardFilter("pending", ADMIN_CARD_FILTERS)).toBe("pending");
    expect(parseDashboardCardFilter("ready-in-store", EMPLOYEE_CARD_FILTERS)).toBe("ready-in-store");
  });
  it("rejects the other dashboard's keys, unknown keys and null", () => {
    expect(parseDashboardCardFilter("ready-in-store", ADMIN_CARD_FILTERS)).toBeNull();
    expect(parseDashboardCardFilter("completed", EMPLOYEE_CARD_FILTERS)).toBeNull();
    expect(parseDashboardCardFilter("nope", ADMIN_CARD_FILTERS)).toBeNull();
    expect(parseDashboardCardFilter(null, ADMIN_CARD_FILTERS)).toBeNull();
  });
  it("rejects inherited Object properties", () => {
    expect(parseDashboardCardFilter("constructor", ADMIN_CARD_FILTERS)).toBeNull();
    expect(parseDashboardCardFilter("toString", EMPLOYEE_CARD_FILTERS)).toBeNull();
  });
});
