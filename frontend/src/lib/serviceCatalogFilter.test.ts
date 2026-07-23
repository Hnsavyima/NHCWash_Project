import { describe, it, expect } from "vitest";
import { filterCatalogServices } from "./serviceCatalogFilter";
import type { ServiceDto } from "@/types";

const svc = (over: Partial<ServiceDto>): ServiceDto => ({
  id: over.id ?? 1,
  name: over.name ?? "Service",
  description: over.description ?? null,
  price: over.price ?? 10,
  pricingUnit: over.pricingUnit ?? "PER_ITEM",
  minQuantity: over.minQuantity ?? null,
  ...over,
});

const catalog: ServiceDto[] = [
  svc({ id: 1, name: "Lavage au kilo", description: "linge au poids", price: 5, pricingUnit: "PER_KG" }),
  svc({ id: 2, name: "Repassage chemise", description: "à la pièce", price: 3, pricingUnit: "PER_ITEM" }),
  svc({ id: 3, name: "Express 24h", description: "traitement accéléré", price: 12, pricingUnit: "FLAT" }),
  svc({ id: 4, name: "Nettoyage costume", description: "pressing", price: 25, pricingUnit: "PER_ITEM" }),
];

describe("filterCatalogServices", () => {
  it("returns everything with empty criteria", () => {
    expect(filterCatalogServices(catalog, {})).toHaveLength(4);
  });

  it("keyword matches name or description, case-insensitive", () => {
    expect(filterCatalogServices(catalog, { query: "KILO" }).map((s) => s.id)).toEqual([1]);
    expect(filterCatalogServices(catalog, { query: "pressing" }).map((s) => s.id)).toEqual([4]);
  });

  it("filters by billing unit (FLAT groups the flat-rate options)", () => {
    expect(filterCatalogServices(catalog, { unit: "PER_KG" }).map((s) => s.id)).toEqual([1]);
    expect(filterCatalogServices(catalog, { unit: "PER_ITEM" }).map((s) => s.id)).toEqual([2, 4]);
    expect(filterCatalogServices(catalog, { unit: "FLAT" }).map((s) => s.id)).toEqual([3]);
  });

  it("filters by inclusive max price", () => {
    expect(filterCatalogServices(catalog, { maxPrice: 5 }).map((s) => s.id)).toEqual([1, 2]);
    expect(filterCatalogServices(catalog, { maxPrice: null })).toHaveLength(4);
  });

  it("combines keyword + type + price with AND semantics", () => {
    expect(
      filterCatalogServices(catalog, { query: "e", unit: "PER_ITEM", maxPrice: 10 }).map((s) => s.id),
    ).toEqual([2]);
  });

  it("returns an empty array when nothing matches", () => {
    expect(filterCatalogServices(catalog, { query: "zzz" })).toEqual([]);
    expect(filterCatalogServices(catalog, { unit: "PER_KG", maxPrice: 1 })).toEqual([]);
  });
});
