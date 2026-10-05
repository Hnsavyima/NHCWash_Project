import { afterEach, describe, expect, it, vi } from "vitest";

import {
  DEFAULT_SCHEDULE,
  dayHoursError,
  formatOpeningHours,
  openingHoursDisplayText,
  parseOpeningHours,
  serializeOpeningHours,
  type WeeklySchedule,
} from "./openingHours";

const LEGACY = "Lundi – vendredi : 9h – 18h\nSamedi : 9h – 13h";
const CLOSED = { fr: "Fermé", en: "Closed", nl: "Gesloten", de: "Geschlossen" } as const;

afterEach(() => {
  vi.restoreAllMocks();
});

describe("parseOpeningHours", () => {
  it("rend l'ancien texte libre tel quel", () => {
    expect(parseOpeningHours(LEGACY)).toEqual({ kind: "legacy", text: LEGACY });
    expect(openingHoursDisplayText(`  ${LEGACY}\n`, "en", CLOSED.en)).toBe(LEGACY);
  });

  it("traite une valeur vide ou absente comme l'absence d'horaires", () => {
    for (const raw of ["", "   ", null, undefined, 42]) {
      expect(parseOpeningHours(raw)).toEqual({ kind: "empty" });
      expect(openingHoursDisplayText(raw, "fr", CLOSED.fr)).toBeNull();
    }
  });

  it("lit un document JSON valide", () => {
    const raw = '{"v":1,"days":{"mon":{"open":"08:30","close":"12:00"},"tue":null,"wed":null,"thu":null,"fri":null,"sat":null,"sun":null}}';
    const parsed = parseOpeningHours(raw);
    expect(parsed.kind).toBe("schedule");
    expect(parsed.kind === "schedule" && parsed.schedule.mon).toEqual({ open: "08:30", close: "12:00" });
    expect(parsed.kind === "schedule" && parsed.schedule.sun).toBeNull();
  });

  it("n'expose jamais un JSON invalide : bloc masqué et avertissement en console", () => {
    const warn = vi.spyOn(console, "warn").mockImplementation(() => {});
    const valid = JSON.parse(serializeOpeningHours(DEFAULT_SCHEDULE));
    const broken = [
      '{"v":1,"days":{"mon":{"open":"09:00"',
      "{}",
      "[]",
      '{"v":2,"days":{}}',
      JSON.stringify({ ...valid, days: { ...valid.days, sun: undefined } }),
      JSON.stringify({ ...valid, days: { ...valid.days, mon: { open: "9h", close: "18:00" } } }),
      JSON.stringify({ ...valid, days: { ...valid.days, mon: { open: "18:00", close: "09:00" } } }),
      JSON.stringify({ ...valid, days: { ...valid.days, mon: "09:00-18:00" } }),
    ];
    for (const raw of broken) {
      expect(parseOpeningHours(raw), raw).toEqual({ kind: "invalid" });
      expect(openingHoursDisplayText(raw, "fr", CLOSED.fr), raw).toBeNull();
    }
    expect(warn).toHaveBeenCalledTimes(broken.length);
  });

  it("retrouve la même grille après sérialisation puis lecture", () => {
    const schedule: WeeklySchedule = { ...DEFAULT_SCHEDULE, wed: null, sun: { open: "10:15", close: "12:45" } };
    const raw = serializeOpeningHours(schedule);
    expect(raw.startsWith('{"v":1,"days":{"mon":')).toBe(true);
    expect(parseOpeningHours(raw)).toEqual({ kind: "schedule", schedule });
  });
});

describe("formatOpeningHours", () => {
  it("regroupe les jours consécutifs aux horaires identiques", () => {
    expect(formatOpeningHours(DEFAULT_SCHEDULE, "fr", CLOSED.fr)).toEqual([
      "Lundi – vendredi : 9h – 18h",
      "Samedi : 9h – 13h",
      "Dimanche : Fermé",
    ]);
    // Mêmes horaires le lundi et le mercredi, mais pas le mardi : pas de regroupement par-dessus un jour.
    const split: WeeklySchedule = { ...DEFAULT_SCHEDULE, tue: { open: "10:00", close: "18:00" } };
    expect(formatOpeningHours(split, "fr", CLOSED.fr).slice(0, 3)).toEqual([
      "Lundi : 9h – 18h",
      "Mardi : 10h – 18h",
      "Mercredi – vendredi : 9h – 18h",
    ]);
  });

  it("rend les jours et les heures dans les quatre langues du site", () => {
    expect(formatOpeningHours(DEFAULT_SCHEDULE, "en", CLOSED.en)).toEqual([
      "Monday – Friday: 9:00 – 18:00",
      "Saturday: 9:00 – 13:00",
      "Sunday: Closed",
    ]);
    expect(formatOpeningHours(DEFAULT_SCHEDULE, "nl", CLOSED.nl)).toEqual([
      "Maandag – vrijdag: 9u – 18u",
      "Zaterdag: 9u – 13u",
      "Zondag: Gesloten",
    ]);
    expect(formatOpeningHours(DEFAULT_SCHEDULE, "de-DE", CLOSED.de)).toEqual([
      "Montag – Freitag: 9:00 – 18:00 Uhr",
      "Samstag: 9:00 – 13:00 Uhr",
      "Sonntag: Geschlossen",
    ]);
    const halfHours: WeeklySchedule = { ...DEFAULT_SCHEDULE, sat: { open: "08:30", close: "12:45" } };
    expect(formatOpeningHours(halfHours, "fr", CLOSED.fr)[1]).toBe("Samedi : 8h30 – 12h45");
    expect(formatOpeningHours(halfHours, "nl", CLOSED.nl)[1]).toBe("Zaterdag: 8u30 – 12u45");
  });

  it("regroupe et libelle les jours fermés, sans jamais produire « undefined »", () => {
    const allClosed: WeeklySchedule = { mon: null, tue: null, wed: null, thu: null, fri: null, sat: null, sun: null };
    expect(formatOpeningHours(allClosed, "fr", CLOSED.fr)).toEqual(["Lundi – dimanche : Fermé"]);
    const weekendClosed: WeeklySchedule = { ...DEFAULT_SCHEDULE, sat: null };
    expect(formatOpeningHours(weekendClosed, "en", CLOSED.en)).toEqual([
      "Monday – Friday: 9:00 – 18:00",
      "Saturday – Sunday: Closed",
    ]);
    for (const lang of ["fr", "en", "nl", "de", "es", undefined, null]) {
      const text = openingHoursDisplayText(serializeOpeningHours(DEFAULT_SCHEDULE), lang, "x");
      expect(text).not.toMatch(/undefined|null|NaN|[{}"]/);
    }
  });
});

describe("dayHoursError", () => {
  it("refuse une heure mal formée et une fermeture qui ne suit pas l'ouverture", () => {
    expect(dayHoursError("09:00", "18:00")).toBeNull();
    expect(dayHoursError("", "18:00")).toBe("time");
    expect(dayHoursError("9:00", "18:00")).toBe("time");
    expect(dayHoursError("09:00", "24:00")).toBe("time");
    expect(dayHoursError("18:00", "09:00")).toBe("range");
    expect(dayHoursError("09:00", "09:00")).toBe("range");
  });
});
