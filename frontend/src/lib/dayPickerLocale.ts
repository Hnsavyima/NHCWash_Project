import type { Locale } from "date-fns";
import { de, enGB, fr, nlBE } from "date-fns/locale";

/**
 * Locale date-fns du calendrier (react-day-picker) pour une langue i18n (ex. `de`, `fr-BE`).
 * Même correspondance que {@link dateLocaleFromI18n} ; date-fns n'a pas de `fr-BE`, d'où `fr`.
 */
export function dayPickerLocaleFromI18n(lang?: string | null): Locale {
  const base = (lang ?? "fr").split("-")[0]?.toLowerCase() ?? "fr";
  switch (base) {
    case "nl":
      return nlBE;
    case "en":
      return enGB;
    case "de":
      return de;
    default:
      return fr;
  }
}
