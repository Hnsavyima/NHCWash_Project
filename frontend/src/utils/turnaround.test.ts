import { describe, it, expect } from "vitest";
import { EXPRESS_SYSTEM_CODE, computeTurnaroundHours, isDeliveryValidForPickup } from "./mockTimeSlots";
import type { TimeSlotDto } from "@/types";

/**
 * Phase 3b business rule — mirrors backend TurnaroundCalculatorTest exactly:
 * empty → 48, no-express → 48, express-only → 24, express+couette → 24.
 */
describe("computeTurnaroundHours (flat 48h, 24h iff Express — mirrors backend)", () => {
  it("empty cart is 48", () => {
    expect(computeTurnaroundHours([])).toBe(48);
  });
  it("no Express is 48 (slow items no longer matter)", () => {
    expect(computeTurnaroundHours([{ systemCode: null }, { systemCode: null }])).toBe(48);
  });
  it("Express only is 24", () => {
    expect(computeTurnaroundHours([{ systemCode: EXPRESS_SYSTEM_CODE }])).toBe(24);
  });
  it("Express + couette is 24", () => {
    expect(computeTurnaroundHours([{ systemCode: EXPRESS_SYSTEM_CODE }, { systemCode: null }])).toBe(24);
  });
});

describe("isDeliveryValidForPickup with the received turnaround", () => {
  const pickup: TimeSlotDto = {
    id: 1,
    slotType: "PICKUP",
    startAt: "2026-08-03T09:00:00",
    endAt: "2026-08-03T11:00:00",
    capacityMax: 8,
    remainingCapacity: 8,
    active: true,
  };
  const delivery = (startAt: string): TimeSlotDto => ({
    id: 2,
    slotType: "DELIVERY",
    startAt,
    endAt: startAt,
    capacityMax: 8,
    remainingCapacity: 8,
    active: true,
  });

  it("24h: next-day delivery valid (blocked under 48h)", () => {
    expect(isDeliveryValidForPickup(pickup, delivery("2026-08-04T11:00:00"), 24)).toBe(true);
    expect(isDeliveryValidForPickup(pickup, delivery("2026-08-04T11:00:00"), 48)).toBe(false);
  });

  it("48h: next-day delivery blocked", () => {
    expect(isDeliveryValidForPickup(pickup, delivery("2026-08-05T11:00:00"), 48)).toBe(true);
    expect(isDeliveryValidForPickup(pickup, delivery("2026-08-04T11:00:00"), 48)).toBe(false);
  });
});
