import { describe, it, expect } from "vitest";
import { WashingMachine, Shirt, BedDouble, Wind, Zap, Droplets } from "lucide-react";
import { serviceIcon } from "./serviceIcon";

describe("serviceIcon — meaningful, language-stable mapping", () => {
  // Every base French name from the seeded catalogue maps to its meaningful icon.
  const cases: [string, typeof WashingMachine][] = [
    ["Linge lavé, séché, plié", WashingMachine],
    ["Linge lavé, repassé, plié", Shirt],
    ["Repassage seul", Shirt],
    ["Linge de maison (draps, housses)", BedDouble],
    ["Chemise lavée et repassée", Shirt],
    ["Nettoyage à sec — pantalon/jupe", Wind],
    ["Nettoyage à sec — costume 2 pcs", Wind],
    ["Nettoyage à sec — manteau/robe", Wind],
    ["Couette synthétique", BedDouble],
    ["Couette plumes", BedDouble],
  ];

  it.each(cases)("maps %s to the right icon", (name, icon) => {
    expect(serviceIcon({ baseName: name })).toBe(icon);
  });

  it("gives the Express option Zap via the systemCode override", () => {
    // systemCode wins even when the name would not otherwise match.
    expect(serviceIcon({ baseName: "Option Express 24h", systemCode: "EXPRESS_24H" })).toBe(Zap);
    expect(serviceIcon({ baseName: "Anything", systemCode: "express_24h" })).toBe(Zap);
  });

  it("falls back to the neutral Droplets icon for unknown / admin-created services", () => {
    expect(serviceIcon({ baseName: "Retouches couture" })).toBe(Droplets);
    expect(serviceIcon({ baseName: "" })).toBe(Droplets);
    expect(serviceIcon({})).toBe(Droplets);
  });

  it("matches on baseName regardless of the language-resolved display name", () => {
    // Dutch display name, French base name → still the French-based icon (language-stable).
    expect(serviceIcon({ name: "Wassen, drogen, vouwen", baseName: "Linge lavé, séché, plié" })).toBe(
      WashingMachine,
    );
    // Dry-clean in German display, French base → Wind.
    expect(serviceIcon({ name: "Chemische Reinigung", baseName: "Nettoyage à sec — costume 2 pcs" })).toBe(Wind);
  });

  it("is accent- and case-insensitive", () => {
    expect(serviceIcon({ baseName: "COUETTE PLUMES" })).toBe(BedDouble);
    expect(serviceIcon({ baseName: "repassage" })).toBe(Shirt);
  });

  it("prefers baseName but uses name when baseName is absent", () => {
    expect(serviceIcon({ name: "Couette synthétique" })).toBe(BedDouble);
  });
});
