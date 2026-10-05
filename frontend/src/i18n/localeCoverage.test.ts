import { describe, expect, it } from "vitest";

import de from "./locales/de.json";
import en from "./locales/en.json";
import fr from "./locales/fr.json";
import nl from "./locales/nl.json";

const LOCALES: Record<string, unknown> = { fr, en, nl, de };

function lookup(dict: unknown, path: string): unknown {
  return path.split(".").reduce<unknown>((acc, part) => {
    if (acc !== null && typeof acc === "object") {
      return (acc as Record<string, unknown>)[part];
    }
    return undefined;
  }, dict);
}

function flatten(node: unknown, prefix = ""): string[] {
  if (node !== null && typeof node === "object" && !Array.isArray(node)) {
    return Object.entries(node as Record<string, unknown>).flatMap(([k, v]) =>
      flatten(v, prefix ? `${prefix}.${k}` : k)
    );
  }
  return [prefix];
}

/** Valeurs des énumérations du back-end affichées à l'écran, par espace de noms i18n. */
const ORDER_STATUSES = ["PENDING", "PAID", "RECEIVED", "PROCESSING", "READY", "DELIVERED", "CANCELLED"];
const ENUM_KEYS: string[] = [
  ...ORDER_STATUSES.map((s) => `status.${s}`),
  "status.REFUNDED",
  ...ORDER_STATUSES.map((s) => `fulfillmentStatus.${s}`),
  ...["PENDING", "SUCCEEDED", "FAILED", "REFUNDED"].map((s) => `paymentStatus.${s}`),
  ...["ONLINE", "CASH", "POS_TERMINAL", "UNPAID"].map((s) => `paymentMode.${s}`),
  ...["RECEPTION", "LIVRAISON"].map((s) => `backoffice.userManagement.subRole_${s}`),
];

describe("couverture des traductions", () => {
  it("traduit chaque valeur d'énumération affichée dans les quatre langues", () => {
    for (const [lang, dict] of Object.entries(LOCALES)) {
      for (const key of ENUM_KEYS) {
        const value = lookup(dict, key);
        expect(typeof value === "string" && value.trim() !== "", `${lang}: ${key}`).toBe(true);
        // Un libellé égal au code brut (« SUCCEEDED ») reviendrait à afficher l'énumération telle quelle.
        expect(value, `${lang}: ${key}`).not.toBe(key.split(/[._]/).pop());
      }
    }
  });

  it("fournit chaque clé du français en anglais, néerlandais et allemand", () => {
    const reference = flatten(fr);
    for (const lang of ["en", "nl", "de"]) {
      const missing = reference.filter((key) => typeof lookup(LOCALES[lang], key) !== "string");
      expect(missing, lang).toEqual([]);
    }
  });
});
