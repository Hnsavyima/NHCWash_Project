import { describe, it, expect } from "vitest";
import {
  isInRange,
  isValidRange,
  sumRevenueInRange,
  countDeliveredInRange,
  popularServicesInRange,
  chooseGranularity,
  daysInclusive,
  revenueBuckets,
} from "./reportsAggregation";
import type { OrderDto, PaymentDto, OrderItemDto } from "@/types";

const pay = (over: Partial<PaymentDto>): PaymentDto =>
  ({ id: 1, orderId: 1, amount: 10, status: "SUCCEEDED", paidAt: null, createdAt: null, ...over }) as PaymentDto;

const item = (name: string, qty: number): OrderItemDto => ({
  serviceName: name,
  resolvedServiceName: name,
  quantity: qty,
  unitPrice: 5,
});

const order = (over: Partial<OrderDto>): OrderDto => ({
  id: 1,
  status: "PENDING",
  totalPrice: 10,
  createdAt: "2026-05-10T09:00:00",
  instructions: null,
  items: [],
  paymentStatus: "PENDING",
  ...over,
});

describe("isInRange (boundary days inclusive)", () => {
  it("includes both endpoints and excludes outside", () => {
    expect(isInRange("2026-05-01T00:00:00", "2026-05-01", "2026-05-31")).toBe(true); // from boundary
    expect(isInRange("2026-05-31T23:59:00", "2026-05-01", "2026-05-31")).toBe(true); // to boundary
    expect(isInRange("2026-04-30T23:59:00", "2026-05-01", "2026-05-31")).toBe(false);
    expect(isInRange("2026-06-01T00:00:00", "2026-05-01", "2026-05-31")).toBe(false);
    expect(isInRange(null, "2026-05-01", "2026-05-31")).toBe(false);
  });
  it("single-day range works", () => {
    expect(isInRange("2026-05-15T12:00:00", "2026-05-15", "2026-05-15")).toBe(true);
    expect(isInRange("2026-05-16T12:00:00", "2026-05-15", "2026-05-15")).toBe(false);
  });
});

describe("isValidRange", () => {
  it("rejects from > to", () => {
    expect(isValidRange("2026-05-10", "2026-05-01")).toBe(false);
    expect(isValidRange("2026-05-10", "2026-05-10")).toBe(true);
    expect(isValidRange("2026-05-01", "2026-05-10")).toBe(true);
  });
});

describe("sumRevenueInRange", () => {
  const payments = [
    pay({ amount: 100, status: "SUCCEEDED", paidAt: "2026-05-05T10:00:00" }),
    pay({ amount: 50, status: "SUCCEEDED", createdAt: "2026-05-31T10:00:00" }), // uses createdAt fallback, to-boundary
    pay({ amount: 999, status: "PENDING", paidAt: "2026-05-06T10:00:00" }), // not succeeded
    pay({ amount: 7, status: "SUCCEEDED", paidAt: "2026-04-30T10:00:00" }), // out of range
  ];
  it("sums only SUCCEEDED payments inside the window", () => {
    expect(sumRevenueInRange(payments, "2026-05-01", "2026-05-31")).toBe(150);
  });
  it("empty range result is 0", () => {
    expect(sumRevenueInRange(payments, "2026-01-01", "2026-01-31")).toBe(0);
  });
});

describe("countDeliveredInRange", () => {
  const orders = [
    order({ id: 1, status: "DELIVERED", createdAt: "2026-05-01T09:00:00" }),
    order({ id: 2, status: "DELIVERED", createdAt: "2026-06-02T09:00:00" }), // out
    order({ id: 3, status: "PENDING", createdAt: "2026-05-10T09:00:00" }), // not delivered
  ];
  it("counts DELIVERED orders in range only", () => {
    expect(countDeliveredInRange(orders, "2026-05-01", "2026-05-31")).toBe(1);
    expect(countDeliveredInRange(orders, "2026-01-01", "2026-01-31")).toBe(0);
  });
});

describe("popularServicesInRange", () => {
  const orders = [
    order({ id: 1, createdAt: "2026-05-05T09:00:00", items: [item("Lavage", 3), item("Repassage", 1)] }),
    order({ id: 2, createdAt: "2026-05-20T09:00:00", items: [item("Lavage", 2)] }),
    order({ id: 3, createdAt: "2026-07-01T09:00:00", items: [item("Lavage", 100)] }), // out of range
  ];
  it("sums quantities per service within range, sorted desc", () => {
    const res = popularServicesInRange(orders, "2026-05-01", "2026-05-31", "Autre");
    expect(res).toEqual([
      { rawName: "Lavage", qty: 5 },
      { rawName: "Repassage", qty: 1 },
    ]);
  });
  it("empty range yields an empty list", () => {
    expect(popularServicesInRange(orders, "2026-01-01", "2026-01-31", "Autre")).toEqual([]);
  });
});

describe("chooseGranularity / daysInclusive", () => {
  it("counts inclusive days and picks day vs month", () => {
    expect(daysInclusive("2026-05-01", "2026-05-01")).toBe(1);
    expect(daysInclusive("2026-05-01", "2026-05-30")).toBe(30);
    expect(chooseGranularity("2026-05-01", "2026-05-30")).toBe("day");
    expect(chooseGranularity("2026-01-01", "2026-12-31")).toBe("month");
  });
});

describe("revenueBuckets", () => {
  it("daily buckets are contiguous and include empty days", () => {
    const payments = [
      pay({ amount: 10, status: "SUCCEEDED", paidAt: "2026-05-01T10:00:00" }),
      pay({ amount: 5, status: "SUCCEEDED", paidAt: "2026-05-03T10:00:00" }),
    ];
    const { granularity, buckets } = revenueBuckets(payments, "2026-05-01", "2026-05-03");
    expect(granularity).toBe("day");
    expect(buckets).toEqual([
      { key: "2026-05-01", revenue: 10 },
      { key: "2026-05-02", revenue: 0 },
      { key: "2026-05-03", revenue: 5 },
    ]);
  });
  it("monthly buckets span the range for long windows", () => {
    const payments = [pay({ amount: 20, status: "SUCCEEDED", paidAt: "2026-02-15T10:00:00" })];
    const { granularity, buckets } = revenueBuckets(payments, "2026-01-01", "2026-12-31");
    expect(granularity).toBe("month");
    expect(buckets).toHaveLength(12);
    expect(buckets[0].key).toBe("2026-01");
    expect(buckets[1]).toEqual({ key: "2026-02", revenue: 20 });
  });
});
