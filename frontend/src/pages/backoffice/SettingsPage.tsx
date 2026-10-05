import { useEffect, useMemo, useState } from "react";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { Textarea } from "@/components/ui/textarea";
import { Save } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { getAdminGlobalSettings, updateAdminGlobalSettings } from "@/services/globalSettings";
import { PUBLIC_GLOBAL_SETTINGS_QUERY_KEY } from "@/hooks/usePublicGlobalSettings";
import type { GlobalSettingsDto } from "@/types";
import { toast } from "@/components/ui/sonner";
import { ApiError } from "@/lib/api";
import {
  DAY_KEYS,
  DEFAULT_SCHEDULE,
  dayHoursError,
  parseOpeningHours,
  serializeOpeningHours,
  weekdayNames,
  type DayKey,
  type WeeklySchedule,
} from "@/lib/openingHours";

const ADMIN_SETTINGS_QUERY_KEY = ["admin", "globalSettings"] as const;

/** number → input string ("" for null). */
function numToStr(v: number | null | undefined): string {
  return v == null ? "" : String(v);
}

/** input string → number|null; empty or invalid/negative → null (rule disabled). */
function strToNum(s: string): number | null {
  const trimmed = s.trim().replace(",", ".");
  if (trimmed === "") return null;
  const n = Number(trimmed);
  return Number.isFinite(n) && n >= 0 ? n : null;
}

type EconForm = { minimumOrderAmount: string; deliveryFee: string; freeDeliveryThreshold: string };

/** Un jour dans l'éditeur : les heures sont conservées quand le jour est fermé, pour le rouvrir sans ressaisie. */
type EditorDay = { isOpen: boolean; open: string; close: string };
type HoursEditor = Record<DayKey, EditorDay>;
type HoursErrors = Partial<Record<DayKey, "time" | "range">>;

function editorFromSchedule(schedule: WeeklySchedule): HoursEditor {
  const editor = {} as HoursEditor;
  for (const key of DAY_KEYS) {
    const day = schedule[key];
    editor[key] = day ? { isOpen: true, ...day } : { isOpen: false, open: "09:00", close: "18:00" };
  }
  return editor;
}

/**
 * Grille de départ : celle déjà enregistrée, sinon les horaires de l'ancien texte libre. La valeur
 * stockée n'est remplacée par le document JSON qu'à l'enregistrement du formulaire.
 */
function editorFromStored(raw: string | null | undefined): HoursEditor {
  const parsed = parseOpeningHours(raw);
  return editorFromSchedule(parsed.kind === "schedule" ? parsed.schedule : DEFAULT_SCHEDULE);
}

function scheduleFromEditor(editor: HoursEditor): WeeklySchedule {
  const schedule = {} as WeeklySchedule;
  for (const key of DAY_KEYS) {
    const day = editor[key];
    schedule[key] = day.isOpen ? { open: day.open, close: day.close } : null;
  }
  return schedule;
}

export default function SettingsPage() {
  const { t, i18n } = useTranslation();
  const queryClient = useQueryClient();
  const [form, setForm] = useState<GlobalSettingsDto | null>(null);
  const [hours, setHours] = useState<HoursEditor>(() => editorFromSchedule(DEFAULT_SCHEDULE));
  const [hoursErrors, setHoursErrors] = useState<HoursErrors>({});
  const dayNames = useMemo(() => weekdayNames(i18n.language), [i18n.language]);
  // Valeur réellement en base (le formulaire ne la modifie plus directement) : texte libre, grille ou illisible.
  const storedHours = useMemo(() => parseOpeningHours(form?.openingHoursDescription), [form?.openingHoursDescription]);
  // Economics values are edited as strings so decimals (e.g. "4.50") type cleanly.
  const [econ, setEcon] = useState<EconForm>({
    minimumOrderAmount: "",
    deliveryFee: "",
    freeDeliveryThreshold: "",
  });

  const { data, isLoading, error } = useQuery({
    queryKey: ADMIN_SETTINGS_QUERY_KEY,
    queryFn: getAdminGlobalSettings,
  });

  useEffect(() => {
    if (data) {
      setForm({ ...data });
      setHours(editorFromStored(data.openingHoursDescription));
      setHoursErrors({});
      setEcon({
        minimumOrderAmount: numToStr(data.minimumOrderAmount),
        deliveryFee: numToStr(data.deliveryFee),
        freeDeliveryThreshold: numToStr(data.freeDeliveryThreshold),
      });
    }
  }, [data]);

  const saveMutation = useMutation({
    mutationFn: updateAdminGlobalSettings,
    onSuccess: (saved) => {
      setForm({ ...saved });
      setHours(editorFromStored(saved.openingHoursDescription));
      setEcon({
        minimumOrderAmount: numToStr(saved.minimumOrderAmount),
        deliveryFee: numToStr(saved.deliveryFee),
        freeDeliveryThreshold: numToStr(saved.freeDeliveryThreshold),
      });
      void queryClient.invalidateQueries({ queryKey: ADMIN_SETTINGS_QUERY_KEY });
      void queryClient.invalidateQueries({ queryKey: PUBLIC_GLOBAL_SETTINGS_QUERY_KEY });
      toast.success(t("backoffice.globalSettings.saveSuccess"));
    },
    onError: (e) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.globalSettings.saveError"));
    },
  });

  const handleChange = (field: keyof GlobalSettingsDto, value: string) => {
    setForm((prev) => (prev ? { ...prev, [field]: value } : prev));
  };

  const updateDay = (key: DayKey, patch: Partial<EditorDay>) => {
    setHours((prev) => ({ ...prev, [key]: { ...prev[key], ...patch } }));
    setHoursErrors((prev) => ({ ...prev, [key]: undefined }));
  };

  const hoursErrorMessage = (kind: "time" | "range") =>
    t(kind === "range" ? "backoffice.settingsForm.openingHoursInvalidRange" : "backoffice.settingsForm.openingHoursInvalidTime");

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!form || saveMutation.isPending) return;
    const errors: HoursErrors = {};
    for (const key of DAY_KEYS) {
      const day = hours[key];
      const problem = day.isOpen ? dayHoursError(day.open, day.close) : null;
      if (problem) errors[key] = problem;
    }
    setHoursErrors(errors);
    const firstError = DAY_KEYS.map((key) => errors[key]).find(Boolean);
    if (firstError) {
      toast.error(hoursErrorMessage(firstError));
      return;
    }
    const body: GlobalSettingsDto = {
      ...form,
      openingHoursDescription: serializeOpeningHours(scheduleFromEditor(hours)),
      minimumOrderAmount: strToNum(econ.minimumOrderAmount),
      deliveryFee: strToNum(econ.deliveryFee),
      freeDeliveryThreshold: strToNum(econ.freeDeliveryThreshold),
    };
    saveMutation.mutate(body);
  };

  if (error) {
    return (
      <BackOfficeLayout>
        <p className="text-sm text-destructive">{t("backoffice.globalSettings.loadError")}</p>
      </BackOfficeLayout>
    );
  }

  return (
    <BackOfficeLayout>
      <div className="space-y-6 pb-24">
        <div>
          <h1 className="font-display text-2xl font-bold text-foreground">{t("backoffice.globalSettings.title")}</h1>
          <p className="text-sm text-muted-foreground">{t("backoffice.globalSettings.subtitle")}</p>
        </div>

        {isLoading || !form ? (
          <div className="py-12 text-center text-muted-foreground">…</div>
        ) : (
          <form onSubmit={(e) => void handleSubmit(e)} className="space-y-8">
            <section className="rounded-xl border border-border bg-card p-6 shadow-card">
              <h2 className="font-display text-lg font-semibold text-foreground">{t("backoffice.settingsForm.identitySection")}</h2>
              <div className="mt-4 space-y-4">
                <div className="space-y-2">
                  <Label htmlFor="gs-company">{t("backoffice.settingsForm.companyName")}</Label>
                  <Input
                    id="gs-company"
                    value={form.companyName}
                    onChange={(e) => handleChange("companyName", e.target.value)}
                    required
                    maxLength={200}
                  />
                </div>
                <div className="space-y-2">
                  <p className="text-sm font-medium leading-none text-foreground">{t("backoffice.settingsForm.openingHours")}</p>
                  <p className="text-xs text-muted-foreground">{t("backoffice.settingsForm.openingHoursHint")}</p>
                  {storedHours.kind === "legacy" ? (
                    <div className="rounded-lg border border-border bg-muted/40 p-3">
                      <p className="text-xs font-medium text-foreground">{t("backoffice.settingsForm.openingHoursLegacyLabel")}</p>
                      <p className="mt-1 whitespace-pre-line text-sm text-muted-foreground">{storedHours.text}</p>
                      <p className="mt-2 text-xs text-muted-foreground">{t("backoffice.settingsForm.openingHoursLegacyHint")}</p>
                    </div>
                  ) : null}
                  {storedHours.kind === "invalid" ? (
                    <p className="text-sm text-destructive" role="alert">
                      {t("backoffice.settingsForm.openingHoursUnreadable")}
                    </p>
                  ) : null}
                  <ul className="divide-y divide-border rounded-lg border border-border">
                    {DAY_KEYS.map((key, idx) => {
                      const day = hours[key];
                      const problem = hoursErrors[key];
                      return (
                        <li key={key} className="flex flex-col gap-2 p-3 sm:flex-row sm:items-center sm:gap-4">
                          <span className="w-28 shrink-0 text-sm font-medium capitalize text-foreground">{dayNames[idx]}</span>
                          <div className="flex items-center gap-2 sm:w-36">
                            <Switch
                              id={`gs-hours-${key}`}
                              checked={day.isOpen}
                              onCheckedChange={(checked) => updateDay(key, { isOpen: checked })}
                              aria-label={`${dayNames[idx]} — ${t("backoffice.settingsForm.openingHoursOpen")}`}
                            />
                            <Label htmlFor={`gs-hours-${key}`} className="text-sm font-normal text-muted-foreground">
                              {day.isOpen ? t("backoffice.settingsForm.openingHoursOpen") : t("landing.openingHoursClosed")}
                            </Label>
                          </div>
                          {day.isOpen ? (
                            <div className="flex flex-col gap-1">
                              <div className="flex items-center gap-2">
                                <Input
                                  type="time"
                                  className="w-[7.5rem]"
                                  value={day.open}
                                  onChange={(e) => updateDay(key, { open: e.target.value })}
                                  aria-label={`${dayNames[idx]} — ${t("backoffice.settingsForm.openingHoursOpensAt")}`}
                                  aria-invalid={problem ? true : undefined}
                                />
                                <span className="text-muted-foreground" aria-hidden>
                                  –
                                </span>
                                <Input
                                  type="time"
                                  className="w-[7.5rem]"
                                  value={day.close}
                                  onChange={(e) => updateDay(key, { close: e.target.value })}
                                  aria-label={`${dayNames[idx]} — ${t("backoffice.settingsForm.openingHoursClosesAt")}`}
                                  aria-invalid={problem ? true : undefined}
                                />
                              </div>
                              {problem ? <p className="text-xs text-destructive">{hoursErrorMessage(problem)}</p> : null}
                            </div>
                          ) : null}
                        </li>
                      );
                    })}
                  </ul>
                </div>
              </div>
            </section>

            <section className="rounded-xl border border-border bg-card p-6 shadow-card">
              <h2 className="font-display text-lg font-semibold text-foreground">{t("backoffice.settingsForm.contactSection")}</h2>
              <div className="mt-4 grid gap-4 sm:grid-cols-2">
                <div className="space-y-2 sm:col-span-2">
                  <Label htmlFor="gs-contact-email">{t("backoffice.settingsForm.contactEmail")}</Label>
                  <Input
                    id="gs-contact-email"
                    type="email"
                    value={form.contactEmail}
                    onChange={(e) => handleChange("contactEmail", e.target.value)}
                    required
                    maxLength={255}
                  />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="gs-phone">{t("backoffice.settingsForm.contactPhone")}</Label>
                  <Input
                    id="gs-phone"
                    value={form.contactPhone}
                    onChange={(e) => handleChange("contactPhone", e.target.value)}
                    required
                    maxLength={80}
                  />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="gs-support">{t("backoffice.settingsForm.supportEmail")}</Label>
                  <Input
                    id="gs-support"
                    type="email"
                    value={form.supportEmail}
                    onChange={(e) => handleChange("supportEmail", e.target.value)}
                    required
                    maxLength={255}
                  />
                </div>
                <div className="space-y-2 sm:col-span-2">
                  <Label htmlFor="gs-address">{t("backoffice.settingsForm.address")}</Label>
                  <Textarea
                    id="gs-address"
                    value={form.address}
                    onChange={(e) => handleChange("address", e.target.value)}
                    required
                    rows={3}
                    maxLength={1000}
                    className="resize-y"
                  />
                </div>
              </div>
            </section>

            <section className="rounded-xl border border-border bg-card p-6 shadow-card">
              <h2 className="font-display text-lg font-semibold text-foreground">{t("backoffice.settingsForm.legalSection")}</h2>
              <div className="mt-4 space-y-2">
                <Label htmlFor="gs-vat">{t("backoffice.settingsForm.vatNumber")}</Label>
                <Input
                  id="gs-vat"
                  value={form.vatNumber}
                  onChange={(e) => handleChange("vatNumber", e.target.value)}
                  required
                  maxLength={120}
                />
              </div>
            </section>

            <section className="rounded-xl border border-border bg-card p-6 shadow-card">
              <h2 className="font-display text-lg font-semibold text-foreground">{t("backoffice.settingsForm.economicsSection")}</h2>
              <p className="mt-1 text-xs text-muted-foreground">{t("backoffice.settingsForm.economicsHint")}</p>
              <div className="mt-4 grid gap-4 sm:grid-cols-3">
                <div className="space-y-2">
                  <Label htmlFor="gs-min-order">{t("backoffice.settingsForm.minimumOrderAmount")}</Label>
                  <Input
                    id="gs-min-order"
                    type="number"
                    inputMode="decimal"
                    min={0}
                    step={0.01}
                    value={econ.minimumOrderAmount}
                    onChange={(e) => setEcon((p) => ({ ...p, minimumOrderAmount: e.target.value }))}
                  />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="gs-delivery-fee">{t("backoffice.settingsForm.deliveryFee")}</Label>
                  <Input
                    id="gs-delivery-fee"
                    type="number"
                    inputMode="decimal"
                    min={0}
                    step={0.01}
                    value={econ.deliveryFee}
                    onChange={(e) => setEcon((p) => ({ ...p, deliveryFee: e.target.value }))}
                  />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="gs-free-threshold">{t("backoffice.settingsForm.freeDeliveryThreshold")}</Label>
                  <Input
                    id="gs-free-threshold"
                    type="number"
                    inputMode="decimal"
                    min={0}
                    step={0.01}
                    value={econ.freeDeliveryThreshold}
                    onChange={(e) => setEcon((p) => ({ ...p, freeDeliveryThreshold: e.target.value }))}
                  />
                </div>
              </div>
            </section>

            <div className="sticky bottom-0 z-10 -mx-2 flex justify-end rounded-xl border border-border bg-card/95 px-4 py-4 shadow-lg backdrop-blur supports-[backdrop-filter]:bg-card/80">
              <Button
                type="submit"
                className="gradient-hero border-0 text-primary-foreground hover:opacity-90"
                size="lg"
                disabled={saveMutation.isPending}
              >
                <Save className="mr-2 h-4 w-4" />
                {t("backoffice.globalSettings.saveButton")}
              </Button>
            </div>
          </form>
        )}
      </div>
    </BackOfficeLayout>
  );
}
