import { describe, expect, it } from "vitest";

import fr from "@/i18n/locales/fr.json";
import { groupTranslationKeys, TRANSLATION_AREAS } from "./translationGroups";

function flatten(node: unknown, prefix = ""): string[] {
  if (node !== null && typeof node === "object" && !Array.isArray(node)) {
    return Object.entries(node as Record<string, unknown>).flatMap(([k, v]) =>
      flatten(v, prefix ? `${prefix}.${k}` : k)
    );
  }
  return [prefix];
}

describe("groupTranslationKeys", () => {
  it("répartit chaque clé dans exactement une section (invariant de totalité)", () => {
    const keys = [
      "landing.hero",
      "auth.createAccount",
      "backoffice.timeSlots.add",
      "backoffice.total",
      "sidebar.orders",
      "Autre",
      "prefixeInconnu.quelqueChose",
    ];
    const sections = groupTranslationKeys(keys);
    const placed = sections.flatMap((s) => s.keys);
    expect(placed.slice().sort()).toEqual(keys.slice().sort());
    expect(placed).toHaveLength(keys.length);
    expect(new Set(placed).size).toBe(keys.length);
  });

  it("conserve la totalité sur le catalogue réel de l'application", () => {
    const keys = flatten(fr);
    const total = groupTranslationKeys(keys).reduce((n, s) => n + s.keys.length, 0);
    expect(keys.length).toBeGreaterThan(500);
    expect(total).toBe(keys.length);
  });

  it("éclate backoffice au deuxième niveau plutôt que d'en faire une section unique", () => {
    const keys = flatten(fr).filter((k) => k.startsWith("backoffice."));
    const sections = groupTranslationKeys(keys);
    expect(sections.length).toBeGreaterThan(5);
    const biggest = Math.max(...sections.map((s) => s.keys.length));
    expect(biggest).toBeLessThan(keys.length / 2);
  });

  it("regroupe les clés posées directement sous backoffice. dans le tableau de bord", () => {
    const sections = groupTranslationKeys(["backoffice.total", "backoffice.timeSlots.add"]);
    const dashboard = sections.find((s) => s.id === "boDashboard");
    expect(dashboard?.keys).toEqual(["backoffice.total"]);
    expect(sections.find((s) => s.id === "boTimeSlots")?.keys).toEqual(["backoffice.timeSlots.add"]);
  });

  it("retient le préfixe le plus long : backoffice.timeSlots l'emporte sur backoffice", () => {
    const sections = groupTranslationKeys(["backoffice.timeSlots.add"]);
    expect(sections.map((s) => s.id)).toEqual(["boTimeSlots"]);
  });

  it("ne découpe pas un libellé de catalogue contenant un point", () => {
    const sections = groupTranslationKeys(["Grand linge de maison.", "Lavage & Repassage", "Autre"]);
    expect(sections).toHaveLength(1);
    expect(sections[0].id).toBe("catalog");
    expect(sections[0].keys).toHaveLength(3);
  });

  it("range une clé technique inconnue dans « Autres textes » plutôt que de la perdre", () => {
    const sections = groupTranslationKeys(["backoffice.nouvelEcran.titre", "totalementInconnu.cle"]);
    const other = sections.find((s) => s.id === "other");
    expect(other?.keys).toEqual(["backoffice.nouvelEcran.titre", "totalementInconnu.cle"]);
  });

  it("omet les sections vides et trie les clés de chaque section", () => {
    const sections = groupTranslationKeys(["nav.services", "nav.home"]);
    expect(sections).toHaveLength(1);
    expect(sections[0].keys).toEqual(["nav.home", "nav.services"]);
  });

  it("n'utilise que des zones déclarées", () => {
    const sections = groupTranslationKeys(flatten(fr));
    for (const s of sections) {
      expect(TRANSLATION_AREAS).toContain(s.area);
    }
  });

  it("expose un intitulé traduit pour chaque section et chaque zone du catalogue réel", () => {
    const dict = fr as Record<string, unknown>;
    const lookup = (path: string) =>
      path.split(".").reduce<unknown>((acc, part) => {
        if (acc !== null && typeof acc === "object") {
          return (acc as Record<string, unknown>)[part];
        }
        return undefined;
      }, dict);

    for (const area of TRANSLATION_AREAS) {
      expect(typeof lookup(`backoffice.i18nManager.areas.${area}`)).toBe("string");
    }
    for (const section of groupTranslationKeys(flatten(fr))) {
      expect(typeof lookup(section.labelKey)).toBe("string");
    }
  });
});
