import type { i18n as I18nApi } from "i18next";

import { markExplicitLanguageChoice } from "./siteDefaultLanguage";

/** Default key used by i18next-browser-languagedetector with `caches: ['localStorage']`. */
const I18NEXT_LNG_STORAGE_KEY = "i18nextLng";

/**
 * Applies the user's persisted locale to i18n and mirrors it to localStorage
 * so the detector stays aligned with the server on the next visit (FR / EN / NL / DE).
 *
 * <p>Marque aussi la langue comme choisie explicitement : tous les chemins qui arrivent ici
 * correspondent à une décision — sélecteur de langue, profil, inscription, ou préférence enregistrée
 * du compte rechargée à la connexion. Ce marquage est ce qui protège le choix du visiteur contre la
 * langue par défaut du site, qui ne s'applique qu'à défaut de choix.
 */
export async function applyPreferredLanguage(i18n: I18nApi, raw?: string | null): Promise<void> {
  const p = raw?.trim().slice(0, 2).toLowerCase();
  if (p !== "fr" && p !== "en" && p !== "nl" && p !== "de") {
    return;
  }
  // Marquage AVANT le changement de langue, et non après : `changeLanguage` rend la main le temps d'une
  // micro-tâche, et la réponse de /public/site-languages peut arriver précisément dans cet intervalle.
  // Elle lirait alors « aucun choix explicite » et écraserait la langue du profil — un membre du personnel
  // en français se retrouvait dans la langue par défaut du site, de façon intermittente.
  markExplicitLanguageChoice();
  await i18n.changeLanguage(p);
  try {
    window.localStorage?.setItem(I18NEXT_LNG_STORAGE_KEY, p);
  } catch {
    /* private mode / blocked storage */
  }
}
