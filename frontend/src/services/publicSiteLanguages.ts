import { apiRequest } from "@/lib/api";

export type PublicSiteLanguageDto = {
  code: string;
  nativeLabel: string;
  /** Langue par défaut du site (réglage administrateur), appliquée au visiteur qui n'a rien choisi. */
  defaultLanguage: boolean;
};

export function getPublicSiteLanguages(): Promise<PublicSiteLanguageDto[]> {
  return apiRequest<PublicSiteLanguageDto[]>("/public/site-languages", { skipAuth: true });
}
