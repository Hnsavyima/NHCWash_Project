import { describe, it, expect, beforeAll } from "vitest";
import i18n from "@/i18n";
import {
  serviceUnit,
  priceUnitSuffix,
  minQuantityLabel,
  effectiveMinQuantity,
  quantityUnitSuffix,
  serviceDelayLabel,
} from "./pricingUnit";

beforeAll(async () => {
  await i18n.changeLanguage("fr");
});

describe("serviceUnit", () => {
  it("defaults to PER_ITEM when the backend omits pricingUnit", () => {
    expect(serviceUnit({ pricingUnit: undefined })).toBe("PER_ITEM");
    expect(serviceUnit({ pricingUnit: "PER_KG" })).toBe("PER_KG");
  });
});

describe("effectiveMinQuantity", () => {
  it("FLAT is always 1", () => {
    expect(effectiveMinQuantity({ pricingUnit: "FLAT", minQuantity: 5 })).toBe(1);
  });
  it("uses the service minimum, defaulting to 1", () => {
    expect(effectiveMinQuantity({ pricingUnit: "PER_KG", minQuantity: 6 })).toBe(6);
    expect(effectiveMinQuantity({ pricingUnit: "PER_KG", minQuantity: null })).toBe(1);
    expect(effectiveMinQuantity({ pricingUnit: "PER_ITEM", minQuantity: null })).toBe(1);
  });
});

describe("priceUnitSuffix (fr / en)", () => {
  it("fr: PER_KG → '/ kg', PER_ITEM → '/ pièce', FLAT → ''", async () => {
    await i18n.changeLanguage("fr");
    expect(priceUnitSuffix(i18n.t, "PER_KG")).toBe("/ kg");
    expect(priceUnitSuffix(i18n.t, "PER_ITEM")).toBe("/ pièce");
    expect(priceUnitSuffix(i18n.t, "FLAT")).toBe("");
  });
  it("en: PER_KG → '/ kg', PER_ITEM → '/ piece'", async () => {
    await i18n.changeLanguage("en");
    expect(priceUnitSuffix(i18n.t, "PER_KG")).toBe("/ kg");
    expect(priceUnitSuffix(i18n.t, "PER_ITEM")).toBe("/ piece");
    await i18n.changeLanguage("fr");
  });
});

describe("minQuantityLabel (fr, pluralized)", () => {
  it("PER_KG → 'min. N kg'; FLAT and null → null", () => {
    expect(minQuantityLabel(i18n.t, "PER_KG", 6)).toBe("min. 6 kg");
    expect(minQuantityLabel(i18n.t, "FLAT", 5)).toBeNull();
    expect(minQuantityLabel(i18n.t, "PER_KG", null)).toBeNull();
  });
  it("PER_ITEM pluralizes: 1 pièce vs 6 pièces", () => {
    expect(minQuantityLabel(i18n.t, "PER_ITEM", 1)).toBe("min. 1 pièce");
    expect(minQuantityLabel(i18n.t, "PER_ITEM", 6)).toBe("min. 6 pièces");
  });
});

describe("quantityUnitSuffix", () => {
  it("kg for PER_KG, empty otherwise", () => {
    expect(quantityUnitSuffix(i18n.t, "PER_KG")).toBe("kg");
    expect(quantityUnitSuffix(i18n.t, "PER_ITEM")).toBe("");
    expect(quantityUnitSuffix(i18n.t, "FLAT")).toBe("");
  });
});

describe("serviceDelayLabel (fr)", () => {
  it("formats a positive delay and returns null otherwise", () => {
    expect(serviceDelayLabel(i18n.t, 48)).toBe("Délai : 48 h");
    expect(serviceDelayLabel(i18n.t, null)).toBeNull();
    expect(serviceDelayLabel(i18n.t, undefined)).toBeNull();
    expect(serviceDelayLabel(i18n.t, 0)).toBeNull();
  });
});
