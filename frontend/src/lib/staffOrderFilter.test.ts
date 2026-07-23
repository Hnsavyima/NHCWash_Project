import { describe, it, expect } from "vitest";
import {
  filterStaffOrders,
  staffOrderMatches,
  distinctServiceNames,
} from "./staffOrderFilter";
import type { OrderDto, OrderItemDto } from "@/types";

const item = (name: string): OrderItemDto => ({
  serviceName: name,
  resolvedServiceName: name,
  quantity: 1,
  unitPrice: 10,
});

const order = (over: Partial<OrderDto>): OrderDto => ({
  id: over.id ?? 1,
  status: over.status ?? "PENDING",
  totalPrice: over.totalPrice ?? 10,
  createdAt: over.createdAt ?? "2026-05-07T10:00:00",
  instructions: null,
  items: over.items ?? [item("Repassage")],
  paymentStatus: over.paymentStatus ?? "PENDING",
  ...over,
});

const orders: OrderDto[] = [
  order({ id: 1, status: "PENDING", createdAt: "2026-05-01T09:00:00", items: [item("Repassage")], paymentMethod: "CARD", paymentStatus: "SUCCEEDED" }),
  order({ id: 2, status: "PAID", createdAt: "2026-05-10T09:00:00", items: [item("Lavage")], paymentMethod: "CASH", paymentStatus: "SUCCEEDED", clientName: "Alice Martin" }),
  order({ id: 3, status: "DELIVERED", createdAt: "2026-05-20T09:00:00", items: [item("Repassage"), item("Express 24h")], paymentStatus: "PENDING" }),
  order({ id: 4, status: "PROCESSING", createdAt: "2026-05-15T09:00:00", items: [item("Lavage")], paymentMethod: "CARD", paymentStatus: "REFUNDED" }),
];

describe("staffOrderMatchesStatus (via staffOrderMatches)", () => {
  it("PROCESSING absorbs PAID", () => {
    expect(filterStaffOrders(orders, { status: "PROCESSING" }).map((o) => o.id)).toEqual([2, 4]);
  });
  it("REFUNDED matches on payment status", () => {
    expect(filterStaffOrders(orders, { status: "REFUNDED" }).map((o) => o.id)).toEqual([4]);
  });
  it("ALL / undefined keeps everything", () => {
    expect(filterStaffOrders(orders, { status: "ALL" })).toHaveLength(4);
    expect(filterStaffOrders(orders, {})).toHaveLength(4);
  });
});

describe("staffOrderMatchesDate", () => {
  it("inclusive from/to on the creation day", () => {
    expect(filterStaffOrders(orders, { dateFrom: "2026-05-10", dateTo: "2026-05-15" }).map((o) => o.id)).toEqual([2, 4]);
    expect(filterStaffOrders(orders, { dateFrom: "2026-05-20" }).map((o) => o.id)).toEqual([3]);
    expect(filterStaffOrders(orders, { dateTo: "2026-05-01" }).map((o) => o.id)).toEqual([1]);
  });
});

describe("staffOrderMatchesService", () => {
  it("matches an exact resolved line name", () => {
    expect(filterStaffOrders(orders, { serviceName: "Lavage" }).map((o) => o.id)).toEqual([2, 4]);
    expect(filterStaffOrders(orders, { serviceName: "Express 24h" }).map((o) => o.id)).toEqual([3]);
  });
});

describe("staffOrderMatchesPaymentMode", () => {
  it("matches derived payment mode (order 4 was refunded from a card payment → ONLINE)", () => {
    expect(filterStaffOrders(orders, { paymentMode: "ONLINE" }).map((o) => o.id)).toEqual([1, 4]);
    expect(filterStaffOrders(orders, { paymentMode: "CASH" }).map((o) => o.id)).toEqual([2]);
    expect(filterStaffOrders(orders, { paymentMode: "UNPAID" }).map((o) => o.id)).toEqual([3]);
  });
});

describe("combined AND semantics", () => {
  it("intersects search + status + date + service + payment mode", () => {
    expect(
      staffOrderMatches(orders[1], {
        search: "alice",
        status: "PROCESSING",
        dateFrom: "2026-05-05",
        serviceName: "Lavage",
        paymentMode: "CASH",
      }),
    ).toBe(true);
    // same order fails once the service filter no longer matches
    expect(
      staffOrderMatches(orders[1], { serviceName: "Repassage", paymentMode: "CASH" }),
    ).toBe(false);
  });

  it("returns empty when filters are contradictory", () => {
    // Only order 4 is REFUNDED, and its mode is ONLINE — so pairing REFUNDED with CASH matches nothing.
    expect(filterStaffOrders(orders, { status: "REFUNDED", paymentMode: "CASH" })).toEqual([]);
  });
});

describe("distinctServiceNames", () => {
  it("collects sorted, de-duplicated line names", () => {
    expect(distinctServiceNames(orders)).toEqual(["Express 24h", "Lavage", "Repassage"]);
  });
});
