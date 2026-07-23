import { describe, it, expect } from "vitest";
import { orderPaymentMode } from "./orderPaymentMode";
import type { OrderDto } from "@/types";

const order = (over: Partial<OrderDto>): OrderDto => ({
  id: over.id ?? 1,
  status: over.status ?? "PENDING",
  totalPrice: over.totalPrice ?? 10,
  createdAt: over.createdAt ?? "2026-05-07T10:00:00",
  instructions: null,
  items: over.items ?? [],
  paymentStatus: over.paymentStatus ?? "PENDING",
  ...over,
});

describe("orderPaymentMode", () => {
  it("derives from the settled payment method first", () => {
    expect(orderPaymentMode(order({ paymentMethod: "CARD" }))).toBe("ONLINE");
    expect(orderPaymentMode(order({ paymentMethod: "CASH" }))).toBe("CASH");
    expect(orderPaymentMode(order({ paymentMethod: "POS_TERMINAL" }))).toBe("POS_TERMINAL");
  });

  it("falls back to checkout intent for paid/refunded orders without a method", () => {
    expect(
      orderPaymentMode(order({ paymentStatus: "SUCCEEDED", checkoutPaymentMode: "ONLINE" })),
    ).toBe("ONLINE");
    expect(
      orderPaymentMode(order({ paymentStatus: "SUCCEEDED", checkoutPaymentMode: "CASH_ON_SITE" })),
    ).toBe("CASH");
    expect(
      orderPaymentMode(order({ paymentStatus: "REFUNDED", checkoutPaymentMode: "ONLINE" })),
    ).toBe("ONLINE");
  });

  it("reports UNPAID when nothing has settled", () => {
    expect(orderPaymentMode(order({ paymentStatus: "PENDING" }))).toBe("UNPAID");
    expect(orderPaymentMode(order({ paymentStatus: "FAILED", checkoutPaymentMode: "ONLINE" }))).toBe(
      "UNPAID",
    );
  });
});
