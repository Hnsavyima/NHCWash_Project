import type { i18n as I18nApi } from "i18next";

import { getPublicTranslations } from "@/services/publicTranslations";

const SUPPORTED = new Set(["fr", "en", "nl", "de"]);

function baseLanguage(raw: string | undefined): string {
  return (raw ?? "").split("-")[0]?.toLowerCase() ?? "";
}

/**
 * Ne retient que des surcharges sûres à appliquer.
 *
 * <p>Une valeur vide effacerait un libellé chez le visiteur : le formulaire d'administration renvoie
 * une chaîne vide pour tout champ laissé vide, donc le cas est facile à produire par inadvertance.
 * Une valeur non textuelle corromprait l'arbre de traduction. Les deux sont écartées ici, en plus du
 * filtrage déjà fait côté serveur.
 */
function keepUsable(raw: unknown): Record<string, string> {
  const out: Record<string, string> = {};
  if (raw === null || typeof raw !== "object" || Array.isArray(raw)) {
    return out;
  }
  for (const [key, value] of Object.entries(raw as Record<string, unknown>)) {
    if (typeof key === "string" && key.length > 0 && typeof value === "string" && value.trim() !== "") {
      out[key] = value;
    }
  }
  return out;
}

/**
 * Applique les textes modifiés par un administrateur par-dessus les traductions embarquées.
 *
 * <p><b>Les fichiers embarqués sont la couche de base et le restent.</b> Ils sont importés
 * statiquement dans {@code i18n/index.ts}, donc présents avant tout appel réseau : le site est
 * intégralement rendu dès le premier affichage, sans dépendre du serveur. Cette fonction ne fait
 * qu'ajouter des valeurs par-dessus, clé par clé.
 *
 * <p><b>Pourquoi {@code addResources} et non {@code addResourceBundle}.</b> La base renvoie des clés
 * plates et pointées (« nav.home ») alors qu'un bundle i18next est un arbre imbriqué. Passer la carte
 * plate à {@code addResourceBundle} créerait des entrées littérales « nav.home » que {@code t()} ne
 * lirait jamais, le séparateur « . » étant interprété comme un chemin. {@code addResources} insère
 * chaque clé via le même calcul de chemin que la lecture : écriture et lecture ne peuvent pas diverger.
 * L'effet reste celui d'une fusion profonde par clé — les 1 200 autres clés ne sont pas touchées.
 *
 * <p>Tout échec — réseau, serveur arrêté, JSON invalide, réponse inattendue — laisse le site sur ses
 * textes embarqués : aucune fusion n'est tentée. Une réponse partielle est indiscernable d'une réponse
 * complète, et c'est voulu : moins de clés signifie simplement moins de surcharges.
 */
export async function applyTranslationOverrides(i18n: I18nApi, rawLang: string): Promise<void> {
  const lang = baseLanguage(rawLang);
  if (!SUPPORTED.has(lang)) {
    return;
  }
  let payload: unknown;
  try {
    payload = await getPublicTranslations(lang);
  } catch {
    return; // serveur injoignable ou en erreur : les textes embarqués font foi
  }

  // La réponse peut arriver après que le visiteur a changé de langue : l'appliquer afficherait des
  // textes néerlandais sur une page passée au français.
  if (baseLanguage(i18n.resolvedLanguage ?? i18n.language) !== lang) {
    return;
  }

  const overrides = keepUsable(payload);
  if (Object.keys(overrides).length === 0) {
    return; // cas normal tant qu'aucun texte n'a été modifié
  }
  i18n.addResources(lang, "translation", overrides);
}

/**
 * Applique les surcharges pour la langue courante, puis à chaque changement de langue — que le
 * changement vienne du sélecteur, du profil du compte ou de la langue par défaut du site.
 */
export function installTranslationOverrides(i18n: I18nApi): void {
  void applyTranslationOverrides(i18n, i18n.resolvedLanguage ?? i18n.language);
  i18n.on("languageChanged", (lng: string) => {
    void applyTranslationOverrides(i18n, lng);
  });
}
