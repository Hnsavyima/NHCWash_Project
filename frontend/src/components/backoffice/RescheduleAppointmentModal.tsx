import { useCallback, useEffect, useState } from "react";
import { format, parseISO, startOfDay } from "date-fns";
import { Loader2 } from "lucide-react";
import { useTranslation } from "react-i18next";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import { Calendar } from "@/components/ui/calendar";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { getTimeSlotsForDate } from "@/services/timeslots";
import { rescheduleStaffAppointment, type StaffPlanningAppointmentDto } from "@/services/staffPlanning";
import { ApiError } from "@/lib/api";
import type { TimeSlotDto } from "@/types";
import { toast } from "@/components/ui/sonner";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";

function formatSlotRange(slot: TimeSlotDto, locale: string): string {
  const a = new Date(slot.startAt);
  const b = new Date(slot.endAt);
  if (Number.isNaN(a.getTime()) || Number.isNaN(b.getTime())) return `ID ${slot.id}`;
  const tf = new Intl.DateTimeFormat(locale, { hour: "2-digit", minute: "2-digit" });
  return `${tf.format(a)} – ${tf.format(b)}`;
}

type Props = {
  appointment: StaffPlanningAppointmentDto | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onSuccess: () => void;
};

export function RescheduleAppointmentModal({ appointment, open, onOpenChange, onSuccess }: Props) {
  const { t, i18n } = useTranslation();
  const slotLocale = dateLocaleFromI18n(i18n.language);

  const [selectedDate, setSelectedDate] = useState<Date>(() => startOfDay(new Date()));
  const [slots, setSlots] = useState<TimeSlotDto[]>([]);
  const [slotsLoading, setSlotsLoading] = useState(false);
  const [slotsError, setSlotsError] = useState<string | null>(null);
  const [slotId, setSlotId] = useState<string>("");
  const [submitting, setSubmitting] = useState(false);

  const appointmentType: "PICKUP" | "DELIVERY" =
    appointment?.appointmentType === "DELIVERY" ? "DELIVERY" : "PICKUP";

  useEffect(() => {
    if (!open || !appointment?.slotStartAt) return;
    try {
      setSelectedDate(startOfDay(parseISO(appointment.slotStartAt)));
    } catch {
      setSelectedDate(startOfDay(new Date()));
    }
    setSlotId("");
    setSlots([]);
    setSlotsError(null);
  }, [open, appointment?.id, appointment?.slotStartAt]);

  useEffect(() => {
    if (!open || !appointment) return;
    let cancelled = false;
    setSlotsLoading(true);
    setSlotsError(null);
    setSlotId("");
    const dateStr = format(selectedDate, "yyyy-MM-dd");
    getTimeSlotsForDate(appointmentType, dateStr)
      .then((rows) => {
        if (cancelled) return;
        const usable = rows.filter((s) => (s.remainingCapacity ?? 0) > 0);
        setSlots(usable);
      })
      .catch((e) => {
        if (!cancelled) {
          setSlotsError(e instanceof ApiError ? e.message : t("auth.errorGeneric"));
          setSlots([]);
        }
      })
      .finally(() => {
        if (!cancelled) setSlotsLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [open, appointment?.id, appointmentType, selectedDate, t]);

  const handleSubmit = useCallback(async () => {
    if (!appointment || !slotId) return;
    const id = Number(slotId);
    if (!Number.isFinite(id)) return;
    setSubmitting(true);
    try {
      const dateStr = format(selectedDate, "yyyy-MM-dd");
      await rescheduleStaffAppointment(appointment.id, dateStr, id);
      onSuccess();
      onOpenChange(false);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : t("auth.errorGeneric"));
    } finally {
      setSubmitting(false);
    }
  }, [appointment, slotId, selectedDate, onOpenChange, onSuccess, t]);

  if (!appointment) return null;

  const cmd = String(appointment.orderId).padStart(3, "0");
  const today = startOfDay(new Date());

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-md">
        <DialogHeader>
          <DialogTitle>{t("backoffice.rescheduleModal.title")}</DialogTitle>
          <DialogDescription>
            {t("backoffice.rescheduleModal.description")}
            <span className="mt-2 block font-mono text-xs text-muted-foreground">
              {t("backoffice.rescheduleModal.orderRef", { cmd })}
            </span>
          </DialogDescription>
        </DialogHeader>

        <div className="space-y-4">
          <div className="space-y-2">
            <Label>{t("backoffice.rescheduleModal.dateLabel")}</Label>
            <Calendar
              mode="single"
              selected={selectedDate}
              onSelect={(d) => {
                if (d) setSelectedDate(startOfDay(d));
              }}
              disabled={(d) => startOfDay(d) < today}
              className="rounded-md border border-border p-2"
            />
          </div>

          <div className="space-y-2">
            <Label>{t("backoffice.rescheduleModal.slotLabel")}</Label>
            {slotsLoading ? (
              <div className="flex items-center gap-2 text-sm text-muted-foreground">
                <Loader2 className="h-4 w-4 animate-spin" />
                {t("backoffice.rescheduleModal.loadingSlots")}
              </div>
            ) : slotsError ? (
              <p className="text-sm text-destructive">{slotsError}</p>
            ) : slots.length === 0 ? (
              <p className="text-sm text-muted-foreground">{t("backoffice.rescheduleModal.noSlots")}</p>
            ) : (
              <Select value={slotId} onValueChange={setSlotId}>
                <SelectTrigger>
                  <SelectValue placeholder={t("backoffice.rescheduleModal.slotLabel")} />
                </SelectTrigger>
                <SelectContent>
                  {slots.map((s) => (
                    <SelectItem key={s.id} value={String(s.id)}>
                      {formatSlotRange(s, slotLocale)}
                      {s.remainingCapacity != null ? ` · +${s.remainingCapacity}` : ""}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            )}
          </div>
        </div>

        <DialogFooter>
          <Button type="button" variant="outline" onClick={() => onOpenChange(false)} disabled={submitting}>
            {t("backoffice.rescheduleModal.cancel")}
          </Button>
          <Button
            type="button"
            onClick={() => void handleSubmit()}
            disabled={submitting || !slotId || slotsLoading || slots.length === 0}
          >
            {submitting ? <Loader2 className="h-4 w-4 animate-spin" /> : null}
            {t("backoffice.rescheduleModal.confirm")}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
