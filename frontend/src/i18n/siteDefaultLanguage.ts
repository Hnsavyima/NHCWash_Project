import type { i18n as I18nApi } from "i18next";

import { getPublicSiteLanguages } from "@/services/publicSiteLanguages";

/** Langues gérées par le site. */
const SUPPORTED = new Set(["fr", "en", "nl", "de"]);

/**
 * Unique entrée de stockage ajoutée par ce mécanisme — la politique de confidentialité énumère les
 * éléments conservés dans le navigateur, donc on tient à un seul. Elle porte deux informations :
 *
 * - `siteDefault` : dernière langue par défaut connue du serveur, pour que la 2ᵉ visite s'affiche
 *   dans la bonne langue **dès le premier rendu**, sans attendre le réseau ;
 * - `explicit` : vrai dès que le visiteur (ou son profil) a réellement déterminé une langue. Tant
 *   qu'il est faux, `i18nextLng` ne contient qu'un résultat de détection automatique, qu'une nouvelle
 *   valeur par défaut du site a le droit de remplacer.
 *
 * Ces deux informations tiennent dans une seule clé précisément pour éviter d'ajouter deux lignes au
 * tableau de la politique de confidentialité.
 */
const STATE_KEY = "nhcwash_language_state";

/** Clé de i18next-browser-languagedetector, également relue par `lib/api.ts` pour `Accept-Language`. */
const I18NEXT_LNG_STORAGE_KEY = "i18nextLng";

type LanguageState = {
  siteDefault: string | null;
  explicit: boolean;
};

const EMPTY_STATE: LanguageState = { siteDefault: null, explicit: false };

function readRaw(key: string): string | null {
  try {
    return window.localStorage?.getItem(key) ?? null;
  } catch {
    return null; // mode privé strict, stockage bloqué
  }
}

function writeRaw(key: string, value: string): void {
  try {
    window.localStorage?.setItem(key, value);
  } catch {
    /* stockage indisponible : on fonctionne en mémoire pour la session */
  }
}

export function readLanguageState(): LanguageState {
  const raw = readRaw(STATE_KEY);
  if (!raw) {
    return { ...EMPTY_STATE };
  }
  try {
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object") {
      return { ...EMPTY_STATE };
    }
    const { siteDefault, explicit } = parsed as Partial<LanguageState>;
    return {
      siteDefault: typeof siteDefault === "string" && SUPPORTED.has(siteDefault) ? siteDefault : null,
      explicit: explicit === true,
    };
  } catch {
    return { ...EMPTY_STATE }; // valeur corrompue : on repart proprement
  }
}

function writeLanguageState(patch: Partial<LanguageState>): void {
  writeRaw(STATE_KEY, JSON.stringify({ ...readLanguageState(), ...patch }));
}

/**
 * À appeler **avant** `i18n.init()`.
 *
 * <p>Reprise des visiteurs antérieurs à cette fonctionnalité : ils ont déjà un `i18nextLng` mais pas
 * d'état. Impossible de savoir après coup s'ils avaient vraiment choisi cette langue ou si elle venait
 * de la détection ; on tranche en faveur du visiteur — sa langue actuelle est traitée comme un choix et
 * n'est pas écrasée par la valeur par défaut du site. Personne ne voit donc sa langue changer sous ses
 * yeux à cause de cette mise à jour.
 */
export function initLanguageState(): void {
  if (readRaw(STATE_KEY) !== null) {
    return;
  }
  const legacyChoice = readRaw(I18NEXT_LNG_STORAGE_KEY);
  writeRaw(
    STATE_KEY,
    JSON.stringify({ siteDefault: null, explicit: Boolean(legacyChoice) } satisfies LanguageState)
  );
}

/** Marque la langue comme explicitement déterminée par le visiteur ou son profil. */
export function markExplicitLanguageChoice(): void {
  writeLanguageState({ explicit: true });
}

/** Langue retenue par le visiteur, ou `undefined` si `i18nextLng` n'est qu'un résultat de détection. */
export function visitorChosenLanguage(): string | undefined {
  if (!readLanguageState().explicit) {
    return undefined;
  }
  const stored = readRaw(I18NEXT_LNG_STORAGE_KEY)?.trim().slice(0, 2).toLowerCase();
  return stored && SUPPORTED.has(stored) ? stored : undefined;
}

/** Dernière langue par défaut du site connue, lue de façon synchrone (aucun appel réseau). */
export function cachedSiteDefaultLanguage(): string | undefined {
  return readLanguageState().siteDefault ?? undefined;
}

/**
 * Récupère la langue par défaut du site et l'applique si le visiteur n'a pas fait de choix.
 *
 * <p>Appelée après le rendu initial : le premier affichage ne dépend jamais du réseau. En cas d'échec
 * (serveur injoignable, hors ligne, réponse invalide) la fonction se termine sans rien changer — le
 * site reste dans la langue issue de la détection locale.
 */
export async function refreshSiteDefaultLanguage(i18n: I18nApi): Promise<void> {
  let siteDefault: string | undefined;
  try {
    const languages = await getPublicSiteLanguages();
    siteDefault = languages
      .find((l) => l.defaultLanguage)
      ?.code?.trim()
      .slice(0, 2)
      .toLowerCase();
  } catch {
    return; // hors ligne / API indisponible : la détection locale fait foi
  }
  if (!siteDefault || !SUPPORTED.has(siteDefault)) {
    return;
  }
  writeLanguageState({ siteDefault });

  if (readLanguageState().explicit) {
    return; // un choix du visiteur prime toujours
  }
  const current = (i18n.resolvedLanguage || i18n.language || "").split("-")[0]?.toLowerCase();
  if (current === siteDefault) {
    return;
  }
  await i18n.changeLanguage(siteDefault);
}
