import { useEffect, useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { Globe, Star } from "lucide-react";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import FlagIcon from "@/components/FlagIcon";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Switch } from "@/components/ui/switch";
import { Badge } from "@/components/ui/badge";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { ApiError } from "@/lib/api";
import {
  getAdminLanguages,
  getAdminTranslations,
  putAdminTranslations,
  setDefaultAdminLanguage,
  toggleAdminLanguage,
  type LanguageAdminDto,
} from "@/services/adminI18n";
import { toast } from "@/components/ui/sonner";
import {
  Accordion,
  AccordionContent,
  AccordionItem,
  AccordionTrigger,
} from "@/components/ui/accordion";
import {
  groupTranslationKeys,
  translationAreaLabelKey,
  TRANSLATION_AREAS,
  type TranslationArea,
} from "@/lib/translationGroups";

const LANG_QUERY = ["admin", "i18n", "languages"] as const;
const transQueryKey = (code: string) => ["admin", "i18n", "translations", code] as const;

/**
 * Écran Multilinguisme : langues du site et éditeur de textes.
 *
 * <p><b>Ce que l'éditeur publie.</b> Le site public rend ses textes depuis les fichiers embarqués
 * (`i18n/locales/*.json`). Cet écran ne les remplace pas : il produit des <i>surcharges</i>, appliquées
 * clé par clé par-dessus, servies par `GET /api/public/translations/{lang}`. Seules les lignes
 * réellement modifiées ici sont publiées — la table contient un instantané ancien du catalogue, dont
 * certaines valeurs ont divergé, et les publier en bloc ferait régresser des textes (dont des mentions
 * légales). Une ligne non modifiée reste donc inerte.
 *
 * <p><b>Limite assumée : couverture.</b> La base ne contient qu'une partie des clés du site (604 sur
 * plus de 1 200 en français) ; les autres n'ont aucune ligne et ne sont pas éditables ici. Ce n'est pas
 * un défaut de rendu : une clé sans ligne est simplement rendue depuis le fichier embarqué.
 *
 * <p><b>Limite assumée : paramètres d'interpolation.</b> Rien ne vérifie qu'une valeur modifiée
 * conserve ses paramètres — supprimer {@code {{count}}} ou {@code {{companyName}}} d'un texte fait
 * disparaître la valeur correspondante côté visiteur. À traiter par une validation ultérieure.
 *
 * <p><b>Retour arrière.</b> Le réglage {@code translationOverridesEnabled} des paramètres généraux
 * ramène tout le site aux textes embarqués au chargement suivant, sans redéploiement.
 */

export default function MultilingualSettings() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();

  const {
    data: languages = [],
    isPending: langsLoading,
    isError: langsError,
    error: langsQueryError,
  } = useQuery({
    queryKey: LANG_QUERY,
    queryFn: getAdminLanguages,
  });

  const [editLang, setEditLang] = useState<string>("fr");
  const [search, setSearch] = useState("");
  const [draft, setDraft] = useState<Record<string, string>>({});
  /** Sections ouvertes hors recherche. Vide au chargement : la page s'ouvre courte. */
  const [openSections, setOpenSections] = useState<string[]>([]);

  useEffect(() => {
    if (!languages.length) return;
    setEditLang((prev) => {
      if (languages.some((l) => l.code === prev)) return prev;
      const def = languages.find((l) => l.defaultLanguage);
      return def?.code ?? languages[0].code;
    });
  }, [languages]);

  const {
    data: entries = [],
    isPending: transLoading,
    isError: transError,
    error: transQueryError,
  } = useQuery({
    queryKey: transQueryKey(editLang),
    queryFn: () => getAdminTranslations(editLang),
    enabled: Boolean(editLang),
  });

  useEffect(() => {
    const next: Record<string, string> = {};
    for (const e of entries) {
      next[e.key] = e.value ?? "";
    }
    setDraft(next);
  }, [entries, editLang]);

  const langsErr =
    langsError && langsQueryError
      ? langsQueryError instanceof ApiError
        ? langsQueryError.message
        : t("backoffice.i18nManager.loadLanguagesError")
      : null;

  const transErr =
    transError && transQueryError
      ? transQueryError instanceof ApiError
        ? transQueryError.message
        : t("backoffice.i18nManager.loadTranslationsError")
      : null;

  /**
   * Recherche sur la clé ET sur le texte : on cherche le plus souvent la formulation dont on se
   * souvient, pas l'identifiant technique. Porte sur l'ensemble des clés, pas sur la section ouverte.
   */
  const filteredKeys = useMemo(() => {
    const q = search.trim().toLowerCase();
    const keys = Object.keys(draft).sort((a, b) => a.localeCompare(b));
    if (!q) return keys;
    return keys.filter(
      (k) => k.toLowerCase().includes(q) || (draft[k] ?? "").toLowerCase().includes(q)
    );
  }, [draft, search]);

  const searching = search.trim().length > 0;

  /** Sections de la langue courante, restreintes aux clés retenues par la recherche. */
  const sections = useMemo(() => groupTranslationKeys(filteredKeys), [filteredKeys]);

  /** En recherche, toutes les sections qui contiennent un résultat s'ouvrent d'elles-mêmes. */
  const accordionValue = useMemo(
    () => (searching ? sections.map((s) => s.id) : openSections),
    [searching, sections, openSections]
  );

  const sectionsByArea = useMemo(
    () =>
      TRANSLATION_AREAS.map((area) => ({
        area,
        sections: sections.filter((s) => s.area === area),
      })).filter((entry) => entry.sections.length > 0),
    [sections]
  );

  /** Valeurs telles que chargées : sert à détecter les modifications non enregistrées. */
  const baseline = useMemo(() => {
    const map: Record<string, string> = {};
    for (const e of entries) {
      map[e.key] = e.value ?? "";
    }
    return map;
  }, [entries]);

  const isDirty = useMemo(
    () => Object.keys(draft).some((k) => draft[k] !== (baseline[k] ?? "")),
    [draft, baseline]
  );

  /**
   * Changer de langue relance la requête et remplace {@code draft} : les modifications non
   * enregistrées disparaissaient sans avertissement. On demande confirmation avant de les perdre.
   */
  const onEditLangChange = (code: string) => {
    if (code === editLang) return;
    if (isDirty && !window.confirm(t("backoffice.i18nManager.unsavedConfirm"))) {
      return;
    }
    setEditLang(code);
  };

  const toggleMutation = useMutation({
    mutationFn: (code: string) => toggleAdminLanguage(code),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: LANG_QUERY });
      void queryClient.invalidateQueries({ queryKey: ["publicSiteLanguages"] });
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.i18nManager.toggleError"));
    },
  });

  const defaultMutation = useMutation({
    mutationFn: (code: string) => setDefaultAdminLanguage(code),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: LANG_QUERY });
      void queryClient.invalidateQueries({ queryKey: ["publicSiteLanguages"] });
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.i18nManager.setDefaultError"));
    },
  });

  const saveMutation = useMutation({
    mutationFn: () => putAdminTranslations(editLang, draft),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: transQueryKey(editLang) });
      toast.success(t("backoffice.i18nManager.saveSuccess"));
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.i18nManager.saveError"));
    },
  });

  const onToggle = (lang: LanguageAdminDto, checked: boolean) => {
    if (checked === lang.active) return;
    toggleMutation.mutate(lang.code);
  };

  const editingMeta = languages.find((l) => l.code === editLang);

  return (
    <BackOfficeLayout>
      <div className="space-y-6">
        <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-start gap-3">
            <div className="mt-0.5 flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
              <Globe className="h-5 w-5" aria-hidden />
            </div>
            <div>
              <h1 className="font-display text-2xl font-bold text-foreground">
                {t("backoffice.i18nManager.pageTitle")}
              </h1>
              <p className="text-sm text-muted-foreground">{t("backoffice.i18nManager.pageSubtitle")}</p>
            </div>
          </div>
        </div>

        <section className="space-y-3">
          <h2 className="text-lg font-semibold tracking-tight">{t("backoffice.i18nManager.sectionLanguages")}</h2>
          <p className="max-w-3xl text-sm text-muted-foreground">{t("backoffice.i18nManager.defaultHint")}</p>
          <DataFetchState loading={langsLoading} error={langsErr} empty={!langsLoading && !langsErr && languages.length === 0}>
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {languages.map((lang) => (
                <div
                  key={lang.code}
                  className="flex flex-col gap-4 rounded-xl border border-border bg-card p-5 shadow-card"
                >
                  <div className="flex items-start justify-between gap-3">
                    <div className="flex items-center gap-3 min-w-0">
                      <FlagIcon code={lang.code} className="h-7 w-10" />
                      <div className="min-w-0">
                        <p className="font-semibold text-foreground truncate">{lang.displayName}</p>
                        <p className="text-xs text-muted-foreground">{lang.nativeLabel}</p>
                      </div>
                    </div>
                    {lang.defaultLanguage ? (
                      <Badge className="shrink-0 bg-primary text-primary-foreground hover:bg-primary">
                        {t("backoffice.i18nManager.defaultBadge")}
                      </Badge>
                    ) : null}
                  </div>
                  <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border pt-4">
                    <div className="flex items-center gap-2">
                      <Switch
                        id={`lang-active-${lang.code}`}
                        checked={lang.active}
                        disabled={toggleMutation.isPending}
                        onCheckedChange={(c) => onToggle(lang, c)}
                        aria-label={t("backoffice.i18nManager.activeLabel")}
                      />
                      <label htmlFor={`lang-active-${lang.code}`} className="text-sm text-muted-foreground cursor-pointer">
                        {t("backoffice.i18nManager.activeLabel")}
                      </label>
                    </div>
                    {!lang.defaultLanguage ? (
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        className="gap-1"
                        disabled={defaultMutation.isPending}
                        onClick={() => defaultMutation.mutate(lang.code)}
                      >
                        <Star className="h-3.5 w-3.5" aria-hidden />
                        {t("backoffice.i18nManager.setDefault")}
                      </Button>
                    ) : null}
                  </div>
                </div>
              ))}
            </div>
          </DataFetchState>
        </section>

        <section className="space-y-3">
          <h2 className="text-lg font-semibold tracking-tight">{t("backoffice.i18nManager.sectionEditor")}</h2>
          <div className="overflow-hidden rounded-xl border border-border bg-card shadow-card">
            <div className="flex flex-col gap-4 border-b border-border bg-muted/30 p-4 sm:flex-row sm:flex-wrap sm:items-end sm:justify-between">
              <div className="space-y-2 min-w-[200px]">
                <p className="text-xs font-medium uppercase tracking-wider text-muted-foreground">
                  {t("backoffice.i18nManager.editorLang")}
                </p>
                <Select
                  value={editLang}
                  onValueChange={onEditLangChange}
                  disabled={langsLoading || languages.length === 0}
                >
                  <SelectTrigger className="w-full sm:w-[260px] bg-background">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {languages.map((l) => (
                      <SelectItem key={l.code} value={l.code}>
                        <span className="flex items-center gap-2">
                          <FlagIcon code={l.code} />
                          {l.nativeLabel}
                        </span>
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
                {editingMeta ? (
                  <p className="text-sm text-muted-foreground">
                    {t("backoffice.i18nManager.editingLabel", { lang: editingMeta.nativeLabel })}
                  </p>
                ) : null}
              </div>
              <div className="flex flex-1 flex-col gap-2 sm:max-w-md sm:flex-1">
                <p className="text-xs font-medium uppercase tracking-wider text-muted-foreground">
                  {t("backoffice.i18nManager.searchLabel")}
                </p>
                <Input
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder={t("backoffice.i18nManager.searchPlaceholder")}
                  className="bg-background"
                />
              </div>
              <Button
                type="button"
                className="gradient-hero border-0 text-primary-foreground hover:opacity-90 sm:self-end"
                disabled={saveMutation.isPending || transLoading || Boolean(transErr)}
                onClick={() => saveMutation.mutate()}
              >
                {t("backoffice.i18nManager.saveButton")}
              </Button>
            </div>

            <DataFetchState loading={transLoading} error={transErr} empty={!transLoading && !transErr && entries.length === 0}>
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-border px-4 py-2">
                <p className="text-xs text-muted-foreground">
                  {t("backoffice.i18nManager.keysLine", {
                    filtered: filteredKeys.length,
                    total: Object.keys(draft).length,
                  })}
                </p>
                {!searching && sections.length > 0 ? (
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    className="h-7 text-xs"
                    onClick={() =>
                      setOpenSections((prev) =>
                        prev.length > 0 ? [] : sections.map((s) => s.id)
                      )
                    }
                  >
                    {openSections.length > 0
                      ? t("backoffice.i18nManager.collapseAll")
                      : t("backoffice.i18nManager.expandAll")}
                  </Button>
                ) : null}
              </div>

              {sections.length === 0 ? (
                <p className="px-4 py-6 text-sm text-muted-foreground">
                  {t("backoffice.i18nManager.noResults")}
                </p>
              ) : (
                <div className="max-h-[min(70vh,640px)] overflow-auto px-4 py-3">
                  {sectionsByArea.map(({ area, sections: areaSections }) => (
                    <div key={area} className="mb-4 last:mb-0">
                      <p className="mb-1 px-1 text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                        {t(translationAreaLabelKey(area as TranslationArea))}
                      </p>
                      <Accordion
                        type="multiple"
                        value={accordionValue}
                        onValueChange={setOpenSections}
                        className="space-y-1"
                      >
                        {areaSections.map((section) => (
                          <AccordionItem
                            key={section.id}
                            value={section.id}
                            className="rounded-lg border border-border px-3"
                          >
                            <AccordionTrigger className="py-2 text-sm hover:no-underline">
                              <span className="flex flex-1 items-center justify-between gap-3 pr-2 text-left">
                                <span className="font-medium">{t(section.labelKey)}</span>
                                <span className="shrink-0 text-xs font-normal text-muted-foreground">
                                  {t(
                                    searching
                                      ? "backoffice.i18nManager.sectionMatchCount"
                                      : "backoffice.i18nManager.sectionKeyCount",
                                    { count: section.keys.length }
                                  )}
                                </span>
                              </span>
                            </AccordionTrigger>
                            <AccordionContent className="pb-3">
                              <table className="w-full min-w-[560px] text-left text-sm">
                                <thead>
                                  <tr className="text-xs font-medium uppercase tracking-wider text-muted-foreground">
                                    <th className="w-[38%] px-2 py-2 align-middle">
                                      {t("backoffice.i18nManager.colKey")}
                                    </th>
                                    <th className="px-2 py-2 align-middle">
                                      {t("backoffice.i18nManager.colValue")}
                                    </th>
                                  </tr>
                                </thead>
                                <tbody>
                                  {section.keys.map((key) => (
                                    <tr key={key} className="border-t border-border/80">
                                      <td className="px-2 py-2 align-top font-mono text-xs text-muted-foreground break-all">
                                        {key}
                                      </td>
                                      <td className="px-2 py-2 align-top">
                                        <Input
                                          value={draft[key] ?? ""}
                                          onChange={(e) =>
                                            setDraft((d) => ({ ...d, [key]: e.target.value }))
                                          }
                                          className="bg-background font-normal"
                                        />
                                      </td>
                                    </tr>
                                  ))}
                                </tbody>
                              </table>
                            </AccordionContent>
                          </AccordionItem>
                        ))}
                      </Accordion>
                    </div>
                  ))}
                </div>
              )}
            </DataFetchState>
          </div>
        </section>
      </div>
    </BackOfficeLayout>
  );
}
