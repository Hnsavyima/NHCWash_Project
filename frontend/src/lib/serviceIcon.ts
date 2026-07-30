import {
  WashingMachine,
  Shirt,
  BedDouble,
  Wind,
  Zap,
  Droplets,
} from "lucide-react";
import type { LucideIcon } from "lucide-react";
import { EXPRESS_SYSTEM_CODE } from "@/utils/mockTimeSlots";

/** Minimal shape needed to resolve an icon — accepts any catalogue service DTO. */
export type IconableService = {
  name?: string | null;
  /** Immutable French base name from the API; preferred so icons stay stable across languages. */
  baseName?: string | null;
  systemCode?: string | null;
};

/** Lowercase + strip diacritics so keyword matching is accent-insensitive ("lavé" → "lave"). */
function normalize(value: string): string {
  return value.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase();
}

/**
 * Ordered keyword rules — first match wins. Matched against the BASE FRENCH name so the icon a
 * service shows is identical in every UI language. More specific buckets (couette, linge de maison,
 * dry-cleaning, chemise, ironing) are tested before the generic wash bucket.
 */
const RULES: { test: (n: string) => boolean; icon: LucideIcon }[] = [
  { test: (n) => n.includes("couette"), icon: BedDouble },
  {
    test: (n) =>
      n.includes("linge de maison") ||
      n.includes("draps") ||
      n.includes("housse") ||
      n.includes("literie"),
    icon: BedDouble,
  },
  // Dry cleaning → Wind (evokes the airy, chemical-free finish; distinct from the wash bucket).
  { test: (n) => n.includes("nettoyage a sec") || n.includes("a sec") || n.includes("pressing"), icon: Wind },
  { test: (n) => n.includes("chemise"), icon: Shirt },
  // Ironing (repassage / repassé). lucide has no iron glyph — Shirt is the canonical garment-care
  // mark and the clearest "freshly pressed" metaphor (Flame would read as fire/heat-hazard).
  { test: (n) => n.includes("repass"), icon: Shirt },
  // Generic wash / laundry.
  { test: (n) => n.includes("lav") || n.includes("seche") || n.includes("linge"), icon: WashingMachine },
];

/**
 * Pick a meaningful, language-stable lucide icon for a catalogue service.
 *
 * Resolution order: the {@link EXPRESS_SYSTEM_CODE} override (→ Zap) wins first; otherwise keyword
 * rules run against the French base name; anything unmatched (e.g. an admin-created service) falls
 * back to the neutral {@link Droplets} mark.
 */
export function serviceIcon(service: IconableService): LucideIcon {
  if ((service.systemCode ?? "").toUpperCase() === EXPRESS_SYSTEM_CODE) {
    return Zap;
  }
  const source = service.baseName ?? service.name ?? "";
  const normalized = normalize(source);
  for (const rule of RULES) {
    if (rule.test(normalized)) {
      return rule.icon;
    }
  }
  return Droplets;
}
