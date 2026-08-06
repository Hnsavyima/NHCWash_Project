import { apiRequest } from "@/lib/api";

/**
 * Textes modifiés depuis l'écran Multilinguisme, sous forme de paires clé → valeur.
 * Les clés absentes — plus de la moitié du catalogue — restent rendues depuis `i18n/locales/*.json`.
 */
export type PublicTranslationOverrides = Record<string, string>;

export function getPublicTranslations(lang: string): Promise<PublicTranslationOverrides> {
  return apiRequest<PublicTranslationOverrides>(
    `/public/translations/${encodeURIComponent(lang)}`,
    { skipAuth: true }
  );
}
