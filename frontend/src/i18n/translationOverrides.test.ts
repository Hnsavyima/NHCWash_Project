import { beforeEach, describe, expect, it, vi } from "vitest";

/**
 * Fusion des textes modifiés depuis l'administration par-dessus les traductions embarquées.
 *
 * <p>C'est le code dont le rayon d'action est le plus large du projet : il touche potentiellement
 * chaque chaîne affichée sur chaque écran. Une erreur ici ne se voit pas sur une page mais sur toutes
 * à la fois — clé brute affichée, libellé vide, ou pire, texte remplacé par une valeur ancienne. D'où
 * une série de cas volontairement hostiles : serveur arrêté, réponse partielle, valeur vide, valeur
 * non textuelle, réponse absurde, langue changée en cours de route.
 *
 * <p>L'invariant tenu par tous ces cas est le même : <b>les fichiers embarqués sont la couche de base
 * et le restent</b>. Aucune réponse du serveur, même incohérente, ne peut retirer une clé ni vider un
 * libellé.
 */

// jsdom n'expose pas localStorage dans ce projet ; i18n/index.ts le lit au chargement du module.
const store = new Map<string, string>();
Object.defineProperty(window, "localStorage", {
  configurable: true,
  value: {
    getItem: (k: string) => (store.has(k) ? store.get(k)! : null),
    setItem: (k: string, v: string) => void store.set(k, String(v)),
    removeItem: (k: string) => void store.delete(k),
    clear: () => store.clear(),
    key: () => null,
    get length() {
      return store.size;
    },
  },
});

const state = vi.hoisted(() => ({ payload: {} as unknown, fail: false }));

vi.mock("@/services/publicTranslations", () => ({
  getPublicTranslations: () =>
    state.fail ? Promise.reject(new Error("serveur injoignable")) : Promise.resolve(state.payload),
}));
vi.mock("@/services/publicSiteLanguages", () => ({
  getPublicSiteLanguages: () => Promise.resolve([]),
}));

async function loadI18n() {
  vi.resetModules();
  const i18n = (await import("./index")).default;
  await new Promise((r) => setTimeout(r, 0));
  await i18n.changeLanguage("fr");
  return i18n;
}

async function applyFr(i18n: Awaited<ReturnType<typeof loadI18n>>) {
  const { applyTranslationOverrides } = await import("./translationOverrides");
  return applyTranslationOverrides(i18n, "fr");
}

describe("applyTranslationOverrides", () => {
  beforeEach(() => {
    store.clear();
    state.fail = false;
    state.payload = {};
  });

  it("serveur en panne : aucune fusion, les textes embarqués restent intacts", async () => {
    const i18n = await loadI18n();
    state.fail = true;
    await expect(applyFr(i18n)).resolves.toBeUndefined();
    expect(i18n.t("nav.services")).toBe("Services");
    expect(i18n.t("nav.home")).toBe("Accueil");
  });

  it("surcharge une clé sans toucher aux autres : fusion, jamais remplacement", async () => {
    const i18n = await loadI18n();
    state.payload = { "nav.services": "Nos prestations" };
    await applyFr(i18n);
    expect(i18n.t("nav.services")).toBe("Nos prestations");
    expect(i18n.t("nav.home")).toBe("Accueil");
    expect(i18n.t("auth.createAccount")).toBe("Créer un compte");
    // Mentions légales : la base contient une valeur ancienne affirmant l'existence d'une société.
    // Elle ne doit jamais remonter par effet de bord d'une surcharge portant sur une autre clé.
    expect(i18n.t("legal.notices.publisherBody")).toContain("n'est pas une société enregistrée");
  });

  it("écarte les valeurs vides ou blanches : aucun libellé ne peut disparaître", async () => {
    const i18n = await loadI18n();
    state.payload = { "nav.home": "", "nav.services": "   " };
    await applyFr(i18n);
    expect(i18n.t("nav.home")).toBe("Accueil");
    expect(i18n.t("nav.services")).toBe("Services");
  });

  it("écarte les valeurs non textuelles", async () => {
    const i18n = await loadI18n();
    state.payload = { "nav.home": 42, "nav.services": null, "auth.createAccount": { x: 1 } };
    await applyFr(i18n);
    expect(i18n.t("nav.home")).toBe("Accueil");
    expect(i18n.t("nav.services")).toBe("Services");
    expect(i18n.t("auth.createAccount")).toBe("Créer un compte");
  });

  it("ignore une réponse qui n'est pas un objet de paires", async () => {
    const i18n = await loadI18n();
    for (const payload of [null, "texte", 5, ["a"]]) {
      state.payload = payload;
      await applyFr(i18n);
    }
    expect(i18n.t("nav.home")).toBe("Accueil");
    expect(i18n.t("nav.services")).toBe("Services");
  });

  it("traite une réponse partielle comme normale : moins de clés = moins de surcharges", async () => {
    const i18n = await loadI18n();
    state.payload = { "nav.home": "Départ" };
    await applyFr(i18n);
    expect(i18n.t("nav.home")).toBe("Départ");
    expect(i18n.t("nav.services")).toBe("Services");
  });

  it("ignore une réponse arrivée après un changement de langue", async () => {
    const i18n = await loadI18n();
    state.payload = { "nav.home": "texte destiné au français" };
    await i18n.changeLanguage("nl");
    const { applyTranslationOverrides } = await import("./translationOverrides");
    await applyTranslationOverrides(i18n, "fr");
    await i18n.changeLanguage("fr");
    expect(i18n.t("nav.home")).toBe("Accueil");
  });

  it("ne retire aucune clé du catalogue", async () => {
    const i18n = await loadI18n();
    const before = Object.keys(i18n.getResourceBundle("fr", "translation")).length;
    state.payload = { "nav.services": "X" };
    await applyFr(i18n);
    expect(Object.keys(i18n.getResourceBundle("fr", "translation")).length).toBe(before);
  });
});
