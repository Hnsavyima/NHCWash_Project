import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";

/**
 * Horaires d'ouverture : lecture tolérante, sérialisation et rendu dans la langue du visiteur.
 *
 * <p>Les horaires vivent dans une seule colonne texte ({@code global_settings.opening_hours_description}).
 * Elle contenait un texte libre, donc une seule langue. Elle contient désormais un petit document JSON
 * versionné, écrit par l'écran Paramètres ; le schéma de la base ne change pas.
 *
 * <p><b>Trois lectures possibles, jamais de JSON à l'écran.</b>
 * <ul>
 *   <li>un texte qui n'est pas du JSON — l'ancien texte libre, ou une sauvegarde ancienne restaurée —
 *       est rendu tel quel, comme avant ;</li>
 *   <li>un document valide est rendu comme une grille, jours et heures traduits ;</li>
 *   <li>une valeur qui <i>ressemble</i> à du JSON (elle commence par « { » ou « [ ») mais ne passe pas
 *       la validation n'est jamais affichée : le bloc est masqué et un avertissement part en console.</li>
 * </ul>
 * La garantie tient à un seul point : les composants publics ne lisent jamais la valeur brute, ils
 * passent par {@link openingHoursDisplayText}, dont la branche « texte libre » est inatteignable pour
 * une valeur commençant par « { » ou « [ ».
 */

export const DAY_KEYS = ["mon", "tue", "wed", "thu", "fri", "sat", "sun"] as const;

export type DayKey = (typeof DAY_KEYS)[number];

/** Une plage par jour, ou {@code null} pour un jour fermé. Heures au format 24 h « HH:MM ». */
export type DayHours = { open: string; close: string } | null;

export type WeeklySchedule = Record<DayKey, DayHours>;

export type ParsedOpeningHours =
  | { kind: "empty" }
  | { kind: "legacy"; text: string }
  | { kind: "schedule"; schedule: WeeklySchedule }
  | { kind: "invalid" };

const FORMAT_VERSION = 1;

const TIME = /^([01]\d|2[0-3]):[0-5]\d$/;

/** Horaires du texte libre d'origine : lundi – vendredi 9h – 18h, samedi 9h – 13h. */
export const DEFAULT_SCHEDULE: WeeklySchedule = {
  mon: { open: "09:00", close: "18:00" },
  tue: { open: "09:00", close: "18:00" },
  wed: { open: "09:00", close: "18:00" },
  thu: { open: "09:00", close: "18:00" },
  fri: { open: "09:00", close: "18:00" },
  sat: { open: "09:00", close: "13:00" },
  sun: null,
};

export function isValidTime(value: unknown): value is string {
  return typeof value === "string" && TIME.test(value);
}

/**
 * Défaut d'une plage, ou {@code null} si elle est correcte. « HH:MM » se compare comme du texte :
 * l'ordre lexicographique est l'ordre chronologique.
 */
export function dayHoursError(open: unknown, close: unknown): "time" | "range" | null {
  if (!isValidTime(open) || !isValidTime(close)) return "time";
  return close > open ? null : "range";
}

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === "object" && !Array.isArray(value);
}

function validateDocument(doc: unknown): WeeklySchedule | null {
  if (!isPlainObject(doc) || doc.v !== FORMAT_VERSION || !isPlainObject(doc.days)) {
    return null;
  }
  const schedule = {} as WeeklySchedule;
  for (const key of DAY_KEYS) {
    const day = doc.days[key];
    if (day === null) {
      schedule[key] = null;
      continue;
    }
    // Un jour absent n'est pas un jour fermé : un document incomplet est rejeté en bloc.
    if (!isPlainObject(day) || dayHoursError(day.open, day.close) !== null) {
      return null;
    }
    schedule[key] = { open: day.open as string, close: day.close as string };
  }
  return schedule;
}

export function parseOpeningHours(raw: unknown): ParsedOpeningHours {
  if (typeof raw !== "string") {
    return { kind: "empty" };
  }
  const text = raw.trim();
  if (text === "") {
    return { kind: "empty" };
  }
  if (!text.startsWith("{") && !text.startsWith("[")) {
    return { kind: "legacy", text };
  }
  let doc: unknown;
  try {
    doc = JSON.parse(text);
  } catch {
    return { kind: "invalid" };
  }
  const schedule = validateDocument(doc);
  return schedule ? { kind: "schedule", schedule } : { kind: "invalid" };
}

export function serializeOpeningHours(schedule: WeeklySchedule): string {
  const days = {} as Record<DayKey, DayHours>;
  for (const key of DAY_KEYS) {
    const day = schedule[key];
    days[key] = day ? { open: day.open, close: day.close } : null;
  }
  return JSON.stringify({ v: FORMAT_VERSION, days });
}

function capitalize(text: string, locale: string): string {
  return text.charAt(0).toLocaleUpperCase(locale) + text.slice(1);
}

/** Noms des jours, lundi en tête, dans la langue demandée (le 1er janvier 2024 est un lundi). */
export function weekdayNames(lang?: string | null): string[] {
  const fmt = new Intl.DateTimeFormat(dateLocaleFromI18n(lang), { weekday: "long", timeZone: "UTC" });
  return DAY_KEYS.map((_, i) => fmt.format(new Date(Date.UTC(2024, 0, 1 + i))));
}

function baseLanguage(lang?: string | null): string {
  return (lang ?? "fr").split("-")[0]?.toLowerCase() ?? "fr";
}

/**
 * Heure dans l'usage écrit de chaque langue du site : « 9h » / « 9h30 » en français, « 9u » / « 9u30 »
 * en néerlandais de Belgique, « 9:00 » en anglais et en allemand. {@code Intl} ne produit que
 * « 09:00 » pour ces quatre locales, d'où ce formatage explicite.
 */
function formatTime(time: string, base: string): string {
  const [hours, minutes] = time.split(":");
  const h = String(Number(hours));
  if (base === "en" || base === "de") {
    return `${h}:${minutes}`;
  }
  const unit = base === "nl" ? "u" : "h";
  return minutes === "00" ? `${h}${unit}` : `${h}${unit}${minutes}`;
}

function formatRange(day: { open: string; close: string }, base: string): string {
  const range = `${formatTime(day.open, base)} – ${formatTime(day.close, base)}`;
  return base === "de" ? `${range} Uhr` : range;
}

function sameHours(a: DayHours, b: DayHours): boolean {
  if (a === null || b === null) return a === b;
  return a.open === b.open && a.close === b.close;
}

/**
 * Une ligne par groupe de jours consécutifs aux horaires identiques, ex. « Lundi – vendredi : 9h – 18h ».
 * Les jours fermés sont affichés avec {@code closedLabel}, déjà traduit par l'appelant.
 */
export function formatOpeningHours(schedule: WeeklySchedule, lang: string | null | undefined, closedLabel: string): string[] {
  const base = baseLanguage(lang);
  const locale = dateLocaleFromI18n(lang);
  const names = weekdayNames(lang);
  const separator = base === "fr" ? " : " : ": ";
  const lines: string[] = [];
  let start = 0;
  while (start < DAY_KEYS.length) {
    const hours = schedule[DAY_KEYS[start]];
    let end = start;
    while (end + 1 < DAY_KEYS.length && sameHours(schedule[DAY_KEYS[end + 1]], hours)) {
      end += 1;
    }
    const days = start === end ? names[start] : `${names[start]} – ${names[end]}`;
    const value = hours ? formatRange(hours, base) : closedLabel;
    lines.push(`${capitalize(days, locale)}${separator}${value}`);
    start = end + 1;
  }
  return lines;
}

let lastUnreadable: unknown;

/** Un seul avertissement par valeur : le pied de page se re-rend souvent, la console ne doit pas défiler. */
function warnUnreadableOnce(raw: unknown): void {
  if (raw === lastUnreadable) return;
  lastUnreadable = raw;
  console.warn("[openingHours] valeur illisible : le bloc des horaires est masqué.");
}

/**
 * Seul point d'entrée des composants publics : le texte à afficher, lignes séparées par « \n », ou
 * {@code null} quand il n'y a rien à montrer (valeur vide, ou valeur illisible).
 */
export function openingHoursDisplayText(raw: unknown, lang: string | null | undefined, closedLabel: string): string | null {
  const parsed = parseOpeningHours(raw);
  switch (parsed.kind) {
    case "legacy":
      return parsed.text;
    case "schedule":
      return formatOpeningHours(parsed.schedule, lang, closedLabel).join("\n");
    case "invalid":
      warnUnreadableOnce(raw);
      return null;
    default:
      return null;
  }
}
