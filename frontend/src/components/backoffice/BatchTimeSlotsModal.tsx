import { type FormEvent, useState } from "react";
import { format, startOfDay } from "date-fns";
import { useTranslation } from "react-i18next";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { toast } from "@/components/ui/sonner";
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
import { Input } from "@/components/ui/input";
import { Calendar } from "@/components/ui/calendar";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { ApiError } from "@/lib/api";
import { generateTimeSlotsBatch, type TimeSlotBatchPayload } from "@/services/adminTimeSlots";

type Props = {
  open: boolean;
  onOpenChange: (open: boolean) => void;
};

export function BatchTimeSlotsModal({ open, onOpenChange }: Props) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [selectedDate, setSelectedDate] = useState<Date>(() => startOfDay(new Date()));
  const [startTime, setStartTime] = useState("09:00");
  const [endTime, setEndTime] = useState("18:00");
  const [intervalMinutes, setIntervalMinutes] = useState("120");
  const [capacity, setCapacity] = useState("5");
  const [slotType, setSlotType] = useState<"PICKUP" | "DELIVERY">("PICKUP");

  const batchMutation = useMutation({
    mutationFn: (payload: TimeSlotBatchPayload) => generateTimeSlotsBatch(payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["adminTimeSlots"] });
      toast.success(t("toast.timeslotsBatchCreated"));
      onOpenChange(false);
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.timeSlots.batchError"));
    },
  });

  const padTimeForApi = (raw: string) => {
    const v = raw.trim();
    const parts = v.split(":");
    if (parts.length >= 2) {
      const h = parts[0]!.padStart(2, "0");
      const m = parts[1]!.slice(0, 2).padStart(2, "0");
      const s = parts[2] != null ? parts[2]!.slice(0, 2).padStart(2, "0") : "00";
      return `${h}:${m}:${s}`;
    }
    return `${v}:00`;
  };

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    const interval = parseInt(intervalMinutes, 10);
    const cap = parseInt(capacity, 10);
    if (!Number.isFinite(interval) || interval < 1) {
      toast.error(t("backoffice.timeSlots.invalidInterval"));
      return;
    }
    if (!Number.isFinite(cap) || cap < 1) {
      toast.error(t("backoffice.timeSlots.invalidCapacity"));
      return;
    }
    const payload: TimeSlotBatchPayload = {
      date: format(selectedDate, "yyyy-MM-dd"),
      startTime: padTimeForApi(startTime),
      endTime: padTimeForApi(endTime),
      intervalMinutes: interval,
      capacity: cap,
      type: slotType,
    };
    batchMutation.mutate(payload);
  };

  const today = startOfDay(new Date());
  const busy = batchMutation.isPending;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-md">
        <form onSubmit={handleSubmit}>
          <DialogHeader>
            <DialogTitle>{t("backoffice.timeSlots.batchTitle")}</DialogTitle>
            <DialogDescription>{t("backoffice.timeSlots.batchDescription")}</DialogDescription>
          </DialogHeader>

          <div className="grid gap-4 py-4">
            <div className="space-y-2">
              <Label>{t("backoffice.timeSlots.fieldDate")}</Label>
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
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-2">
                <Label htmlFor="batch-start">{t("backoffice.timeSlots.fieldStartTime")}</Label>
                <Input
                  id="batch-start"
                  type="time"
                  value={startTime}
                  onChange={(ev) => setStartTime(ev.target.value)}
                  disabled={busy}
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="batch-end">{t("backoffice.timeSlots.fieldEndTime")}</Label>
                <Input
                  id="batch-end"
                  type="time"
                  value={endTime}
                  onChange={(ev) => setEndTime(ev.target.value)}
                  disabled={busy}
                />
              </div>
            </div>
            <div className="space-y-2">
              <Label htmlFor="batch-interval">{t("backoffice.timeSlots.fieldInterval")}</Label>
              <Input
                id="batch-interval"
                type="number"
                min={1}
                step={1}
                value={intervalMinutes}
                onChange={(ev) => setIntervalMinutes(ev.target.value)}
                disabled={busy}
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="batch-cap">{t("backoffice.timeSlots.fieldCapacity")}</Label>
              <Input
                id="batch-cap"
                type="number"
                min={1}
                step={1}
                value={capacity}
                onChange={(ev) => setCapacity(ev.target.value)}
                disabled={busy}
              />
            </div>
            <div className="space-y-2">
              <Label>{t("backoffice.timeSlots.fieldType")}</Label>
              <Select value={slotType} onValueChange={(v) => setSlotType(v as "PICKUP" | "DELIVERY")} disabled={busy}>
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="PICKUP">{t("backoffice.timeSlots.typePickup")}</SelectItem>
                  <SelectItem value="DELIVERY">{t("backoffice.timeSlots.typeDelivery")}</SelectItem>
                </SelectContent>
              </Select>
            </div>
          </div>

          <DialogFooter className="gap-2 sm:gap-0">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)} disabled={busy}>
              {t("backoffice.timeSlots.cancel")}
            </Button>
            <Button type="submit" disabled={busy}>
              {busy ? t("backoffice.timeSlots.generating") : t("backoffice.timeSlots.generate")}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
