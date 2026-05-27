import { useEffect, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { CalendarClock, Pencil, Trash2 } from "lucide-react";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import { BatchTimeSlotsModal } from "@/components/backoffice/BatchTimeSlotsModal";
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
import { deleteTimeSlot, getAdminTimeSlots, updateTimeSlot } from "@/services/adminTimeSlots";
import type { TimeSlotDto } from "@/types";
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
