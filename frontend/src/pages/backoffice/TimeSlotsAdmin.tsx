import { useEffect, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { CalendarClock, CalendarDays, Pencil, Plus, RefreshCw, Trash2 } from "lucide-react";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import { BatchTimeSlotsModal } from "@/components/backoffice/BatchTimeSlotsModal";
import { SlotTemplateModal } from "@/components/backoffice/SlotTemplateModal";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Switch } from "@/components/ui/switch";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { ApiError } from "@/lib/api";
import {
  deleteTimeSlot,
  generateSlotsNow,
  getAdminTimeSlots,
  getSlotGenerationSettings,
  updateSlotGenerationSettings,
  updateTimeSlot,
} from "@/services/adminTimeSlots";
import {
  createClosurePeriod,
  deleteClosurePeriod,
  getClosurePeriods,
} from "@/services/closurePeriods";
import { deleteSlotTemplate, getSlotTemplates, seedStandardWeek } from "@/services/slotTemplates";
import type { ClosurePeriodDto, RecurringSlotTemplateDto, TimeSlotDto } from "@/types";
import { groupSlotsByCalendarDay, formatSlotTimeRange } from "@/utils/mockTimeSlots";
import { toast } from "@/components/ui/sonner";
import { Pagination } from "@/components/ui/pagination";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";

export default function TimeSlotsAdmin() {
  const { t, i18n } = useTranslation();
  const queryClient = useQueryClient();
  const slotLocale = dateLocaleFromI18n(i18n.language);

  const [batchOpen, setBatchOpen] = useState(false);
  const [editSlot, setEditSlot] = useState<TimeSlotDto | null>(null);
  const [editCapacity, setEditCapacity] = useState("");
  const [editActive, setEditActive] = useState(true);
  const [deleteSlot, setDeleteSlot] = useState<TimeSlotDto | null>(null);
  const [currentPage, setCurrentPage] = useState(1);

  const {
    data: slots = [],
    isPending: loading,
    isError,
    error: queryError,
  } = useQuery({
    queryKey: ["adminTimeSlots"],
    queryFn: getAdminTimeSlots,
  });

  const error =
    isError && queryError instanceof ApiError
      ? queryError.message
      : isError
        ? t("backoffice.timeSlots.loadError")
        : null;

  const sourceData = useMemo(() => groupSlotsByCalendarDay(slots, slotLocale), [slots, slotLocale]);

  useEffect(() => {
    setCurrentPage(1);
  }, [slots.length, i18n.language]);

  const ITEMS_PER_PAGE = 10;
  const totalPages = Math.ceil(sourceData.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(currentPage, totalPages || 1));
  const paginatedData = sourceData.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  const updateMutation = useMutation({
    mutationFn: ({ id, capacityMax, active }: { id: number; capacityMax: number; active: boolean }) =>
      updateTimeSlot(id, { capacityMax, active }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["adminTimeSlots"] });
      toast.success(t("toast.timeslotsUpdated"));
      setEditSlot(null);
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.timeSlots.saveError"));
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteTimeSlot(id),
    onSuccess: (result) => {
      void queryClient.invalidateQueries({ queryKey: ["adminTimeSlots"] });
      if (result.hardDeleted) {
        toast.success(t("toast.timeslotsDeleted"));
      } else {
        toast.success(t("toast.timeslotsDeactivated"));
      }
      setDeleteSlot(null);
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.timeSlots.deleteError"));
    },
  });

  // --- Automatic generation settings ---
  const { data: genSettings } = useQuery({
    queryKey: ["adminSlotGenerationSettings"],
    queryFn: getSlotGenerationSettings,
  });
  const [autoEnabled, setAutoEnabled] = useState(true);
  const [horizonDays, setHorizonDays] = useState("14");

  useEffect(() => {
    if (genSettings) {
      setAutoEnabled(genSettings.autoGenerationEnabled);
      setHorizonDays(String(genSettings.slotGenerationHorizonDays));
    }
  }, [genSettings]);

  const settingsMutation = useMutation({
    mutationFn: (payload: { autoGenerationEnabled: boolean; slotGenerationHorizonDays: number }) =>
      updateSlotGenerationSettings(payload),
    onSuccess: (saved) => {
      queryClient.setQueryData(["adminSlotGenerationSettings"], saved);
      toast.success(t("toast.slotSettingsSaved"));
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.timeSlots.auto.saveError"));
    },
  });

  const generateNowMutation = useMutation({
    mutationFn: generateSlotsNow,
    onSuccess: (result) => {
      void queryClient.invalidateQueries({ queryKey: ["adminTimeSlots"] });
      if (result.skipped) {
        toast.info(t("backoffice.timeSlots.auto.generateSkipped"));
      } else {
        toast.success(t("backoffice.timeSlots.auto.generateDone", { count: result.created }));
      }
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.timeSlots.auto.generateError"));
    },
  });

  const saveSettings = () => {
    const horizon = parseInt(horizonDays, 10);
    if (!Number.isFinite(horizon) || horizon < 1 || horizon > 365) {
      toast.error(t("backoffice.timeSlots.auto.invalidHorizon"));
      return;
    }
    settingsMutation.mutate({ autoGenerationEnabled: autoEnabled, slotGenerationHorizonDays: horizon });
  };

  // --- Recurring rules ---
  const { data: templates = [] } = useQuery({
    queryKey: ["adminSlotTemplates"],
    queryFn: getSlotTemplates,
  });
  const [templateModalOpen, setTemplateModalOpen] = useState(false);
  const [editingTemplate, setEditingTemplate] = useState<RecurringSlotTemplateDto | null>(null);
  const [deleteTemplateTarget, setDeleteTemplateTarget] = useState<RecurringSlotTemplateDto | null>(null);

  const deleteTemplateMutation = useMutation({
    mutationFn: (id: number) => deleteSlotTemplate(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["adminSlotTemplates"] });
      toast.success(t("toast.slotTemplateDeleted"));
      setDeleteTemplateTarget(null);
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.timeSlots.recurring.deleteError"));
    },
  });

  const [seedConfirmOpen, setSeedConfirmOpen] = useState(false);
  const seedMutation = useMutation({
    mutationFn: () => seedStandardWeek(),
    onSuccess: (result) => {
      void queryClient.invalidateQueries({ queryKey: ["adminSlotTemplates"] });
      void queryClient.invalidateQueries({ queryKey: ["adminTimeSlots"] });
      setSeedConfirmOpen(false);
      toast.success(
        t("backoffice.timeSlots.recurring.seedDone", {
          created: result.rulesCreated,
          skipped: result.rulesSkipped,
          slots: result.slotsCreated,
        }),
      );
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.timeSlots.recurring.seedError"));
    },
  });

  const openCreateTemplate = () => {
    setEditingTemplate(null);
    setTemplateModalOpen(true);
  };
  const openEditTemplate = (tpl: RecurringSlotTemplateDto) => {
    setEditingTemplate(tpl);
    setTemplateModalOpen(true);
  };

  // --- Closure periods ---
  const { data: closures = [] } = useQuery({
    queryKey: ["adminClosures"],
    queryFn: getClosurePeriods,
  });
  const [closureStart, setClosureStart] = useState("");
  const [closureEnd, setClosureEnd] = useState("");
  const [closureReason, setClosureReason] = useState("");

  const createClosureMutation = useMutation({
    mutationFn: (payload: { startDate: string; endDate: string; reason?: string }) =>
      createClosurePeriod(payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["adminClosures"] });
      toast.success(t("toast.closureCreated"));
      setClosureStart("");
      setClosureEnd("");
      setClosureReason("");
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.timeSlots.closures.saveError"));
    },
  });

  const deleteClosureMutation = useMutation({
    mutationFn: (id: number) => deleteClosurePeriod(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["adminClosures"] });
      toast.success(t("toast.closureDeleted"));
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.timeSlots.closures.deleteError"));
    },
  });

  const submitClosure = () => {
    if (!closureStart || !closureEnd) {
      toast.error(t("backoffice.timeSlots.closures.invalidDates"));
      return;
    }
    if (closureEnd < closureStart) {
      toast.error(t("backoffice.timeSlots.closures.invalidRange"));
      return;
    }
    createClosureMutation.mutate({
      startDate: closureStart,
      endDate: closureEnd,
      reason: closureReason.trim() || undefined,
    });
  };

  const openEdit = (s: TimeSlotDto) => {
    setEditSlot(s);
    setEditCapacity(String(s.capacityMax));
    setEditActive(s.active !== false);
  };

  const submitEdit = () => {
    if (!editSlot) return;
    const cap = parseInt(editCapacity, 10);
    if (!Number.isFinite(cap) || cap < 1) {
      toast.error(t("backoffice.timeSlots.invalidCapacity"));
      return;
    }
    updateMutation.mutate({ id: editSlot.id, capacityMax: cap, active: editActive });
  };

  const slotTypeLabel = (type: string) =>
    type === "DELIVERY" ? t("backoffice.timeSlots.typeDelivery") : t("backoffice.timeSlots.typePickup");

  return (
    <BackOfficeLayout>
      <div className="space-y-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h1 className="font-display text-2xl font-bold text-foreground">{t("backoffice.timeSlots.pageTitle")}</h1>
            <p className="text-sm text-muted-foreground">{t("backoffice.timeSlots.pageSubtitle")}</p>
          </div>
          <Button type="button" className="gradient-hero border-0 text-primary-foreground hover:opacity-90" onClick={() => setBatchOpen(true)}>
            <CalendarClock className="mr-2 h-4 w-4" />
            {t("backoffice.timeSlots.generateButton")}
          </Button>
        </div>

        <BatchTimeSlotsModal open={batchOpen} onOpenChange={setBatchOpen} />
        <SlotTemplateModal open={templateModalOpen} onOpenChange={setTemplateModalOpen} template={editingTemplate} />

        {/* Automatic generation */}
        <section className="rounded-xl border border-border bg-card p-6 shadow-card">
          <div className="mb-4">
            <h2 className="font-display text-lg font-semibold text-foreground">{t("backoffice.timeSlots.auto.title")}</h2>
            <p className="text-sm text-muted-foreground">{t("backoffice.timeSlots.auto.subtitle")}</p>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="flex items-center justify-between rounded-lg border border-border px-3 py-2">
              <Label htmlFor="auto-enabled" className="cursor-pointer">
                {t("backoffice.timeSlots.auto.enabled")}
              </Label>
              <Switch
                id="auto-enabled"
                checked={autoEnabled}
                onCheckedChange={setAutoEnabled}
                disabled={settingsMutation.isPending}
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="auto-horizon">{t("backoffice.timeSlots.auto.horizon")}</Label>
              <Input
                id="auto-horizon"
                type="number"
                min={1}
                max={365}
                step={1}
                value={horizonDays}
                onChange={(e) => setHorizonDays(e.target.value)}
                disabled={settingsMutation.isPending}
              />
            </div>
          </div>
          <div className="mt-4 flex flex-wrap gap-2">
            <Button type="button" onClick={saveSettings} disabled={settingsMutation.isPending}>
              {settingsMutation.isPending ? t("backoffice.timeSlots.saving") : t("backoffice.timeSlots.save")}
            </Button>
            <Button
              type="button"
              variant="outline"
              onClick={() => generateNowMutation.mutate()}
              disabled={generateNowMutation.isPending}
            >
              <RefreshCw className={`mr-2 h-4 w-4 ${generateNowMutation.isPending ? "animate-spin" : ""}`} />
              {generateNowMutation.isPending
                ? t("backoffice.timeSlots.auto.generating")
                : t("backoffice.timeSlots.auto.generateNow")}
            </Button>
          </div>
        </section>

        {/* Recurring rules */}
        <section className="rounded-xl border border-border bg-card p-6 shadow-card">
          <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="font-display text-lg font-semibold text-foreground">{t("backoffice.timeSlots.recurring.title")}</h2>
              <p className="text-sm text-muted-foreground">{t("backoffice.timeSlots.recurring.subtitle")}</p>
            </div>
            <div className="flex flex-wrap gap-2">
              <Button
                type="button"
                className="gradient-hero border-0 text-primary-foreground hover:opacity-90"
                onClick={() => setSeedConfirmOpen(true)}
                disabled={seedMutation.isPending}
              >
                <CalendarDays className="mr-2 h-4 w-4" />
                {t("backoffice.timeSlots.recurring.seedButton")}
              </Button>
              <Button type="button" variant="outline" onClick={openCreateTemplate}>
                <Plus className="mr-2 h-4 w-4" />
                {t("backoffice.timeSlots.recurring.add")}
              </Button>
            </div>
          </div>
          {templates.length === 0 ? (
            <p className="text-sm text-muted-foreground">{t("backoffice.timeSlots.recurring.empty")}</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[640px] text-left text-sm">
                <thead>
                  <tr className="border-b border-border bg-muted/40 text-xs font-medium uppercase tracking-wider text-muted-foreground">
                    <th className="px-4 py-3">{t("backoffice.timeSlots.recurring.colDay")}</th>
                    <th className="px-4 py-3">{t("backoffice.timeSlots.colType")}</th>
                    <th className="px-4 py-3">{t("backoffice.timeSlots.recurring.colRange")}</th>
                    <th className="px-4 py-3">{t("backoffice.timeSlots.colCapacity")}</th>
                    <th className="px-4 py-3">{t("backoffice.timeSlots.colStatus")}</th>
                    <th className="px-4 py-3 text-right">{t("backoffice.timeSlots.colActions")}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {templates.map((tpl) => {
                    const active = tpl.active !== false;
                    return (
                      <tr key={tpl.id} className="hover:bg-muted/30">
                        <td className="px-4 py-3 font-medium text-foreground">
                          {t(`backoffice.timeSlots.recurring.days.${tpl.dayOfWeek}`)}
                        </td>
                        <td className="px-4 py-3">{slotTypeLabel(tpl.slotType)}</td>
                        <td className="px-4 py-3 tabular-nums">
                          {tpl.startTime.slice(0, 5)} – {tpl.endTime.slice(0, 5)}
                        </td>
                        <td className="px-4 py-3 tabular-nums">{tpl.capacityMax}</td>
                        <td className="px-4 py-3">
                          {active ? (
                            <Badge className="bg-success/15 text-success">{t("backoffice.timeSlots.statusActive")}</Badge>
                          ) : (
                            <Badge variant="secondary">{t("backoffice.timeSlots.statusInactive")}</Badge>
                          )}
                        </td>
                        <td className="px-4 py-3 text-right">
                          <div className="flex justify-end gap-1">
                            <Button
                              type="button"
                              variant="ghost"
                              size="icon"
                              className="h-9 w-9"
                              onClick={() => openEditTemplate(tpl)}
                              aria-label={t("backoffice.timeSlots.edit")}
                            >
                              <Pencil className="h-4 w-4" />
                            </Button>
                            <Button
                              type="button"
                              variant="ghost"
                              size="icon"
                              className="h-9 w-9 text-destructive hover:text-destructive"
                              onClick={() => setDeleteTemplateTarget(tpl)}
                              aria-label={t("backoffice.timeSlots.delete")}
                            >
                              <Trash2 className="h-4 w-4" />
                            </Button>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </section>

        {/* Closure periods */}
        <section className="rounded-xl border border-border bg-card p-6 shadow-card">
          <div className="mb-4">
            <h2 className="font-display text-lg font-semibold text-foreground">{t("backoffice.timeSlots.closures.title")}</h2>
            <p className="text-sm text-muted-foreground">{t("backoffice.timeSlots.closures.subtitle")}</p>
          </div>
          <div className="grid gap-3 sm:grid-cols-4 sm:items-end">
            <div className="space-y-2">
              <Label htmlFor="closure-start">{t("backoffice.timeSlots.closures.startDate")}</Label>
              <Input
                id="closure-start"
                type="date"
                value={closureStart}
                onChange={(e) => setClosureStart(e.target.value)}
                disabled={createClosureMutation.isPending}
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="closure-end">{t("backoffice.timeSlots.closures.endDate")}</Label>
              <Input
                id="closure-end"
                type="date"
                value={closureEnd}
                onChange={(e) => setClosureEnd(e.target.value)}
                disabled={createClosureMutation.isPending}
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="closure-reason">{t("backoffice.timeSlots.closures.reason")}</Label>
              <Input
                id="closure-reason"
                type="text"
                value={closureReason}
                onChange={(e) => setClosureReason(e.target.value)}
                disabled={createClosureMutation.isPending}
                placeholder={t("backoffice.timeSlots.closures.reasonPlaceholder")}
              />
            </div>
            <Button type="button" onClick={submitClosure} disabled={createClosureMutation.isPending}>
              <Plus className="mr-2 h-4 w-4" />
              {t("backoffice.timeSlots.closures.add")}
            </Button>
          </div>
          {closures.length === 0 ? (
            <p className="mt-4 text-sm text-muted-foreground">{t("backoffice.timeSlots.closures.empty")}</p>
          ) : (
            <ul className="mt-4 divide-y divide-border rounded-lg border border-border">
              {closures.map((c: ClosurePeriodDto) => (
                <li key={c.id} className="flex items-center justify-between gap-3 px-4 py-3">
                  <div>
                    <p className="text-sm font-medium tabular-nums text-foreground">
                      {c.startDate} → {c.endDate}
                    </p>
                    {c.reason ? <p className="text-sm text-muted-foreground">{c.reason}</p> : null}
                  </div>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    className="h-9 w-9 text-destructive hover:text-destructive"
                    onClick={() => deleteClosureMutation.mutate(c.id)}
                    disabled={deleteClosureMutation.isPending}
                    aria-label={t("backoffice.timeSlots.delete")}
                  >
                    <Trash2 className="h-4 w-4" />
                  </Button>
                </li>
              ))}
            </ul>
          )}
        </section>

        <AlertDialog open={seedConfirmOpen} onOpenChange={(o) => !seedMutation.isPending && setSeedConfirmOpen(o)}>
          <AlertDialogContent>
            <AlertDialogHeader>
              <AlertDialogTitle>{t("backoffice.timeSlots.recurring.seedConfirmTitle")}</AlertDialogTitle>
              <AlertDialogDescription>
                {t("backoffice.timeSlots.recurring.seedConfirmDescription")}
              </AlertDialogDescription>
            </AlertDialogHeader>
            <AlertDialogFooter>
              <AlertDialogCancel disabled={seedMutation.isPending}>
                {t("backoffice.timeSlots.cancel")}
              </AlertDialogCancel>
              <AlertDialogAction
                disabled={seedMutation.isPending}
                onClick={(e) => {
                  e.preventDefault();
                  seedMutation.mutate();
                }}
              >
                {seedMutation.isPending
                  ? t("backoffice.timeSlots.auto.generating")
                  : t("backoffice.timeSlots.recurring.seedConfirm")}
              </AlertDialogAction>
            </AlertDialogFooter>
          </AlertDialogContent>
        </AlertDialog>

        <AlertDialog
          open={deleteTemplateTarget != null}
          onOpenChange={(o) => !o && setDeleteTemplateTarget(null)}
        >
          <AlertDialogContent>
            <AlertDialogHeader>
              <AlertDialogTitle>{t("backoffice.timeSlots.recurring.deleteConfirmTitle")}</AlertDialogTitle>
              <AlertDialogDescription>
                {t("backoffice.timeSlots.recurring.deleteConfirmDescription")}
              </AlertDialogDescription>
            </AlertDialogHeader>
            <AlertDialogFooter>
              <AlertDialogCancel disabled={deleteTemplateMutation.isPending}>
                {t("backoffice.timeSlots.cancel")}
              </AlertDialogCancel>
              <AlertDialogAction
                disabled={deleteTemplateMutation.isPending || !deleteTemplateTarget}
                onClick={(e) => {
                  e.preventDefault();
                  if (deleteTemplateTarget) deleteTemplateMutation.mutate(deleteTemplateTarget.id);
                }}
                className="bg-destructive text-destructive-foreground hover:bg-destructive/90"
              >
                {t("backoffice.timeSlots.deleteConfirm")}
              </AlertDialogAction>
            </AlertDialogFooter>
          </AlertDialogContent>
        </AlertDialog>

        <Dialog open={editSlot != null} onOpenChange={(o) => !o && setEditSlot(null)}>
          <DialogContent className="sm:max-w-md">
            <DialogHeader>
              <DialogTitle>{t("backoffice.timeSlots.editTitle")}</DialogTitle>
              <DialogDescription>{t("backoffice.timeSlots.editDescription")}</DialogDescription>
            </DialogHeader>
            {editSlot ? (
              <div className="grid gap-4 py-2">
                <p className="text-sm text-muted-foreground">
                  {formatSlotTimeRange(editSlot.startAt, editSlot.endAt, slotLocale)} · {slotTypeLabel(editSlot.slotType)}
                </p>
                <div className="space-y-2">
                  <Label htmlFor="edit-cap">{t("backoffice.timeSlots.fieldCapacity")}</Label>
                  <Input
                    id="edit-cap"
                    type="number"
                    min={1}
                    value={editCapacity}
                    onChange={(e) => setEditCapacity(e.target.value)}
                    disabled={updateMutation.isPending}
                  />
                </div>
                <div className="flex items-center justify-between rounded-lg border border-border px-3 py-2">
                  <Label htmlFor="edit-active" className="cursor-pointer">
                    {t("backoffice.timeSlots.fieldActive")}
                  </Label>
                  <Switch id="edit-active" checked={editActive} onCheckedChange={setEditActive} disabled={updateMutation.isPending} />
                </div>
              </div>
            ) : null}
            <DialogFooter className="gap-2 sm:gap-0">
              <Button type="button" variant="outline" onClick={() => setEditSlot(null)} disabled={updateMutation.isPending}>
                {t("backoffice.timeSlots.cancel")}
              </Button>
              <Button type="button" onClick={submitEdit} disabled={updateMutation.isPending || !editSlot}>
                {updateMutation.isPending ? t("backoffice.timeSlots.saving") : t("backoffice.timeSlots.save")}
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>

        <AlertDialog open={deleteSlot != null} onOpenChange={(o) => !o && setDeleteSlot(null)}>
          <AlertDialogContent>
            <AlertDialogHeader>
              <AlertDialogTitle>{t("backoffice.timeSlots.deleteConfirmTitle")}</AlertDialogTitle>
              <AlertDialogDescription>{t("backoffice.timeSlots.deleteConfirmDescription")}</AlertDialogDescription>
            </AlertDialogHeader>
            <AlertDialogFooter>
              <AlertDialogCancel disabled={deleteMutation.isPending}>{t("backoffice.timeSlots.cancel")}</AlertDialogCancel>
              <AlertDialogAction
                disabled={deleteMutation.isPending || !deleteSlot}
                onClick={(e) => {
                  e.preventDefault();
                  if (deleteSlot) deleteMutation.mutate(deleteSlot.id);
                }}
                className="bg-destructive text-destructive-foreground hover:bg-destructive/90"
              >
                {t("backoffice.timeSlots.deleteConfirm")}
              </AlertDialogAction>
            </AlertDialogFooter>
          </AlertDialogContent>
        </AlertDialog>

        <DataFetchState loading={loading} error={error} empty={!loading && !error && slots.length === 0}>
          <div className="space-y-8">
            {paginatedData.map((group) => (
              <section key={group.dateKey} className="space-y-3">
                <h2 className="font-display text-lg font-semibold text-foreground">{group.label}</h2>
                <div className="overflow-hidden rounded-xl border border-border bg-card shadow-card">
                  <div className="overflow-x-auto">
                    <table className="w-full min-w-[640px] text-left text-sm">
                      <thead>
                        <tr className="border-b border-border bg-muted/40 text-xs font-medium uppercase tracking-wider text-muted-foreground">
                          <th className="px-4 py-3">{t("backoffice.timeSlots.colWindow")}</th>
                          <th className="px-4 py-3">{t("backoffice.timeSlots.colType")}</th>
                          <th className="px-4 py-3">{t("backoffice.timeSlots.colCapacity")}</th>
                          <th className="px-4 py-3">{t("backoffice.timeSlots.colRemaining")}</th>
                          <th className="px-4 py-3">{t("backoffice.timeSlots.colStatus")}</th>
                          <th className="px-4 py-3 text-right">{t("backoffice.timeSlots.colActions")}</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-border">
                        {group.slots.map((s) => {
                          const active = s.active !== false;
                          return (
                            <tr key={s.id} className="hover:bg-muted/30">
                              <td className="px-4 py-3 font-medium tabular-nums text-foreground">
                                {formatSlotTimeRange(s.startAt, s.endAt, slotLocale)}
                              </td>
                              <td className="px-4 py-3">{slotTypeLabel(s.slotType)}</td>
                              <td className="px-4 py-3 tabular-nums">{s.capacityMax}</td>
                              <td className="px-4 py-3 tabular-nums text-muted-foreground">{s.remainingCapacity ?? "—"}</td>
                              <td className="px-4 py-3">
                                {active ? (
                                  <Badge className="bg-success/15 text-success">{t("backoffice.timeSlots.statusActive")}</Badge>
                                ) : (
                                  <Badge variant="secondary">{t("backoffice.timeSlots.statusInactive")}</Badge>
                                )}
                              </td>
                              <td className="px-4 py-3 text-right">
                                <div className="flex justify-end gap-1">
                                  <Button
                                    type="button"
                                    variant="ghost"
                                    size="icon"
                                    className="h-9 w-9"
                                    onClick={() => openEdit(s)}
                                    aria-label={t("backoffice.timeSlots.edit")}
                                  >
                                    <Pencil className="h-4 w-4" />
                                  </Button>
                                  <Button
                                    type="button"
                                    variant="ghost"
                                    size="icon"
                                    className="h-9 w-9 text-destructive hover:text-destructive"
                                    onClick={() => setDeleteSlot(s)}
                                    aria-label={t("backoffice.timeSlots.delete")}
                                  >
                                    <Trash2 className="h-4 w-4" />
                                  </Button>
                                </div>
                              </td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>
                </div>
              </section>
            ))}
          </div>
          {totalPages > 1 ? (
            <div className="mt-4 border-t border-gray-100 pt-4 pb-2 dark:border-gray-800">
              <Pagination
                className="border-t-0 bg-transparent"
                currentPage={page}
                totalPages={totalPages}
                onPageChange={setCurrentPage}
              />
            </div>
          ) : null}
        </DataFetchState>
      </div>
    </BackOfficeLayout>
  );
}
