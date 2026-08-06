/**
 * Regroupement des clés de traduction en sections lisibles pour l'écran Multilinguisme.
 *
 * <p>L'éditeur listait 604 clés triées alphabétiquement, découpées en 61 pages de 10 : les textes d'un
 * même écran se retrouvaient éparpillés sur plusieurs pages et rien n'indiquait quelles zones du site
 * existaient. On regroupe donc par préfixe technique, avec un intitulé lisible par un administrateur.
 *
 * <p>Le regroupement par premier segment seul ne suffit pas : {@code backoffice} pèse 247 clés sur 604,
 * soit 41 % — une section unique aurait reproduit la liste illisible dans une boîte. Ce préfixe est
 * donc éclaté à son deuxième niveau, les autres restent à un niveau : d'où une table de correspondance
 * explicite plutôt qu'une règle automatique.
 *
 * <p><b>Totalité.</b> Chaque clé tombe dans exactement une section : la recherche du préfixe le plus long
 * échoue au pire sur la section de repli {@code other}. La somme des effectifs est donc toujours égale au
 * nombre de clés fournies — invariant vérifié par les tests. C'est ce qui garantit qu'une clé présente
 * dans une seule langue (l'allemand porte 50 clés techniques absentes du français) ne peut pas devenir
 * invisible dans l'éditeur.
 */

/** Zones affichées comme intertitres non repliables, dans cet ordre. */
export const TRANSLATION_AREAS = ["public", "account", "backoffice", "misc"] as const;

export type TranslationArea = (typeof TRANSLATION_AREAS)[number];

export type TranslationSection = {
  /** Identifiant stable : valeur d'item de l'accordéon et suffixe de la clé d'intitulé. */
  id: string;
  area: TranslationArea;
  /** Clé i18n de l'intitulé lisible, ex. « Créneaux horaires ». */
  labelKey: string;
  keys: string[];
};

type SectionDef = {
  id: string;
  area: TranslationArea;
  /** Préfixes techniques rattachés, comparés sur une frontière de segment. */
  prefixes: string[];
  /**
   * Nombre exact de segments exigé. Sert au tableau de bord du back-office, qui rassemble les clés
   * posées directement sous {@code backoffice.} (backoffice.total, backoffice.actions…). Sans cette
   * contrainte, un futur {@code backoffice.nouvelEcran.*} y atterrirait sous un intitulé faux ; il
   * rejoint « Autres textes », ce qui est visible et donc corrigeable.
   */
  exactDepth?: number;
};

/**
 * Une clé « technique » est un chemin pointé en camelCase. Tout le reste est une entrée de catalogue :
 * le libellé français d'un service sert lui-même de clé (voir {@code i18n/catalog.ts}), et certains
 * contiennent un point final — « Grand linge de maison. ». Découper ces clés sur le point fabriquerait
 * des sections nommées d'après une demi-phrase, d'où un test positif plutôt qu'un simple split.
 */
const TECHNICAL_KEY = /^[a-z][A-Za-z0-9]*(\.[A-Za-z0-9_]+)+$/;

const SECTION_DEFS: SectionDef[] = [
  // --- Site public ---
  { id: "landing", area: "public", prefixes: ["landing"] },
  { id: "nav", area: "public", prefixes: ["nav"] },
  { id: "services", area: "public", prefixes: ["services"] },
  { id: "contact", area: "public", prefixes: ["contactPage", "contact"] },
  { id: "legal", area: "public", prefixes: ["legal"] },

  // --- Compte et commandes ---
  { id: "auth", area: "account", prefixes: ["auth"] },
  { id: "password", area: "account", prefixes: ["forgotPassword", "resetPassword"] },
  { id: "profile", area: "account", prefixes: ["profile"] },
  { id: "newOrder", area: "account", prefixes: ["newOrder"] },
  { id: "orders", area: "account", prefixes: ["orders", "orderDetail"] },
  { id: "invoices", area: "account", prefixes: ["invoices"] },
  { id: "dashboard", area: "account", prefixes: ["dashboard"] },
  { id: "statuses", area: "account", prefixes: ["status", "fulfillmentStatus", "paymentStatus"] },

  // --- Back-office ---
  { id: "boTimeSlots", area: "backoffice", prefixes: ["backoffice.timeSlots"] },
  { id: "boApi", area: "backoffice", prefixes: ["backoffice.apiPage"] },
  { id: "boReports", area: "backoffice", prefixes: ["backoffice.reportsPage"] },
  { id: "boServices", area: "backoffice", prefixes: ["backoffice.servicesTariffs"] },
  { id: "boWip", area: "backoffice", prefixes: ["backoffice.wip"] },
  { id: "boSettingsForm", area: "backoffice", prefixes: ["backoffice.settingsForm"] },
  { id: "boReschedule", area: "backoffice", prefixes: ["backoffice.rescheduleModal"] },
  { id: "boStub", area: "backoffice", prefixes: ["backoffice.stub"] },
  { id: "boStaffOrder", area: "backoffice", prefixes: ["backoffice.staffOrderDetail"] },
  { id: "boEmployee", area: "backoffice", prefixes: ["backoffice.employee"] },
  { id: "boScanner", area: "backoffice", prefixes: ["backoffice.orderScanner"] },
  { id: "boOrders", area: "backoffice", prefixes: ["backoffice.ordersManagement"] },
  { id: "boGlobalSettings", area: "backoffice", prefixes: ["backoffice.globalSettings"] },
  { id: "boUsers", area: "backoffice", prefixes: ["backoffice.userManagement"] },
  { id: "boI18n", area: "backoffice", prefixes: ["backoffice.i18nManager"] },
  { id: "boDashboard", area: "backoffice", prefixes: ["backoffice"], exactDepth: 2 },

  // --- Divers ---
  { id: "sidebar", area: "misc", prefixes: ["sidebar"] },
  { id: "toast", area: "misc", prefixes: ["toast"] },
  { id: "placeholder", area: "misc", prefixes: ["placeholder"] },
  { id: "catalog", area: "misc", prefixes: [] },
  { id: "other", area: "misc", prefixes: [] },
];

/** Section de repli des clés techniques non rattachées, pour préserver la totalité. */
const FALLBACK_ID = "other";
/** Section des libellés de catalogue (clés non techniques). */
const CATALOG_ID = "catalog";

export function translationSectionLabelKey(id: string): string {
  return `backoffice.i18nManager.groups.${id}`;
}

export function translationAreaLabelKey(area: TranslationArea): string {
  return `backoffice.i18nManager.areas.${area}`;
}

function matches(key: string, def: SectionDef): boolean {
  if (def.exactDepth !== undefined && key.split(".").length !== def.exactDepth) {
    return false;
  }
  return def.prefixes.some((p) => key === p || key.startsWith(`${p}.`));
}

/** Section d'accueil d'une clé : préfixe le plus long qui corresponde, sinon repli. */
function sectionIdFor(key: string): string {
  if (!TECHNICAL_KEY.test(key)) {
    return CATALOG_ID;
  }
  let bestId = FALLBACK_ID;
  let bestLength = -1;
  for (const def of SECTION_DEFS) {
    if (!matches(key, def)) {
      continue;
    }
    const length = Math.max(...def.prefixes.map((p) => p.length));
    if (length > bestLength) {
      bestLength = length;
      bestId = def.id;
    }
  }
  return bestId;
}

/**
 * Répartit les clés en sections, dans l'ordre de {@link SECTION_DEFS}. Les sections vides sont omises :
 * le français n'a aucune clé {@code backoffice.i18nManager}, inutile d'afficher une section à zéro.
 * Les clés de chaque section sont triées alphabétiquement.
 */
export function groupTranslationKeys(keys: string[]): TranslationSection[] {
  const buckets = new Map<string, string[]>();
  for (const key of keys) {
    const id = sectionIdFor(key);
    const bucket = buckets.get(id);
    if (bucket) {
      bucket.push(key);
    } else {
      buckets.set(id, [key]);
    }
  }
  return SECTION_DEFS.filter((def) => (buckets.get(def.id)?.length ?? 0) > 0).map((def) => ({
    id: def.id,
    area: def.area,
    labelKey: translationSectionLabelKey(def.id),
    keys: (buckets.get(def.id) ?? []).sort((a, b) => a.localeCompare(b)),
  }));
}
