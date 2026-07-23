import { describe, it, expect } from "vitest";
import { computeOrderEconomics, type OrderEconomicsSettings } from "./orderEconomics";

const DEFAULTS: OrderEconomicsSettings = {
  minimumOrderAmount: 25,
  deliveryFee: 5,
  freeDeliveryThreshold: 50,
};

describe("computeOrderEconomics", () => {
  it("case 4 — 42 € cart: charges the delivery fee, total 47.00", () => {
    const e = computeOrderEconomics(42, DEFAULTS);
    expect(e.feeApplies).toBe(true);
    expect(e.feeAmount).toBe(5);
    expect(e.freeDeliveryReached).toBe(false);
    expect(e.grandTotal).toBe(47);
    expect(e.belowMinimum).toBe(false);
  });

  it("case 5 — 56 € cart: no fee, free delivery reached, total unchanged", () => {
    const e = computeOrderEconomics(56, DEFAULTS);
    expect(e.feeApplies).toBe(false);
    expect(e.feeAmount).toBe(0);
    expect(e.freeDeliveryReached).toBe(true);
    expect(e.grandTotal).toBe(56);
  });

  it("case 6 — 20 € cart: below the minimum order, missing 5.00", () => {
    const e = computeOrderEconomics(20, DEFAULTS);
    expect(e.belowMinimum).toBe(true);
    expect(e.missingForMinimum).toBe(5);
  });

  it("exactly at the free-delivery threshold waives the fee", () => {
    const e = computeOrderEconomics(50, DEFAULTS);
    expect(e.feeApplies).toBe(false);
    expect(e.freeDeliveryReached).toBe(true);
    expect(e.grandTotal).toBe(50);
  });

  it("null settings disable every rule (no fee, no minimum)", () => {
    const e = computeOrderEconomics(10, {
      minimumOrderAmount: null,
      deliveryFee: null,
      freeDeliveryThreshold: null,
    });
    expect(e.feeApplies).toBe(false);
    expect(e.belowMinimum).toBe(false);
    expect(e.grandTotal).toBe(10);
  });

  it("IN_STORE never charges a delivery fee (even below the threshold)", () => {
    const e = computeOrderEconomics(42, DEFAULTS, "IN_STORE");
    expect(e.feeApplies).toBe(false);
    expect(e.feeAmount).toBe(0);
    expect(e.freeDeliveryReached).toBe(false);
    expect(e.grandTotal).toBe(42);
    // The minimum-order rule still applies in-store.
    expect(computeOrderEconomics(20, DEFAULTS, "IN_STORE").belowMinimum).toBe(true);
  });

  it("null threshold means the fee always applies below infinity", () => {
    const e = computeOrderEconomics(999, {
      minimumOrderAmount: null,
      deliveryFee: 5,
      freeDeliveryThreshold: null,
    });
    expect(e.feeApplies).toBe(true);
    expect(e.grandTotal).toBe(1004);
    expect(e.freeDeliveryReached).toBe(false);
  });
});
