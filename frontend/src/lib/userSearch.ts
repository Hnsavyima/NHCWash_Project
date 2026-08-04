/**
 * Recherche partagée par les deux listes de personnes du back-office : l'administration des comptes
 * et l'annuaire client du personnel.
 *
 * <p>La normalisation reprend À L'IDENTIQUE la convention déjà en place dans `lib/serviceIcon.ts`
 * (`normalize("NFD")` + suppression des diacritiques + minuscules) : « Jerome » trouve « Jérôme »,
 * « SCHAERBEEK » trouve « Schaerbeek ». Aucune nouvelle convention n'est introduite.
 *
 * <p>Le filtrage est volontairement CÔTÉ CLIENT : les deux points d'entrée renvoient la liste
 * complète (aucun `Pageable` côté serveur), et la pagination du back-office découpe déjà ce tableau
 * complet. La recherche s'applique donc à l'ensemble des comptes puis la pagination est recalculée —
 * jamais à la seule page affichée.
 */

/** Minuscules, sans accents. Même implémentation que `serviceIcon.ts`. */
export function normalizeSearchText(value: string): string {
  return value
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase();
}

/**
 * Vrai si TOUS les mots de la requête apparaissent dans au moins un des champs (correspondance
 * partielle, insensible à la casse et aux accents). Découper la requête en mots permet à
 * « dupont bruxelles » de trouver une personne dont le nom et l'adresse portent chacun un des mots.
 *
 * <p>Une requête vide ou composée d'espaces ne filtre rien.
 */
export function matchesUserSearch(
  fields: ReadonlyArray<string | number | null | undefined>,
  query: string,
): boolean {
  const terms = normalizeSearchText(query).split(/\s+/).filter(Boolean);
  if (terms.length === 0) return true;
  const haystack = fields
    .filter((f) => f !== null && f !== undefined && f !== "")
    .map((f) => normalizeSearchText(String(f)))
    .join(" ");
  return terms.every((term) => haystack.includes(term));
}
