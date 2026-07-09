import { type FormEvent, useEffect, useState } from "react";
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
import { Switch } from "@/components/ui/switch";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { ApiError } from "@/lib/api";
import { createSlotTemplate, updateSlotTemplate } from "@/services/slotTemplates";
import { DAYS_OF_WEEK, type DayOfWeek, type RecurringSlotTemplateDto } from "@/types";

type Props = {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  /** null → create mode. */
  template: RecurringSlotTemplateDto | null;
};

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

export function SlotTemplateModal({ open, onOpenChange, template }: Props) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();

  const [dayOfWeek, setDayOfWeek] = useState<DayOfWeek>("MONDAY");
  const [slotType, setSlotType] = useState<"PICKUP" | "DELIVERY">("PICKUP");
  const [startTime, setStartTime] = useState("09:00");
  const [endTime, setEndTime] = useState("12:00");
  const [capacity, setCapacity] = useState("5");
  const [active, setActive] = useState(true);

  useEffect(() => {
    if (!open) return;
    if (template) {
      setDayOfWeek(template.dayOfWeek);
      setSlotType(template.slotType);
      setStartTime(template.startTime.slice(0, 5));
      setEndTime(template.endTime.slice(0, 5));
      setCapacity(String(template.capacityMax));
      setActive(template.active !== false);
    } else {
      setDayOfWeek("MONDAY");
      setSlotType("PICKUP");
      setStartTime("09:00");
      setEndTime("12:00");
      setCapacity("5");
      setActive(true);
    }
  }, [open, template]);

  const saveMutation = useMutation({
    mutationFn: () => {
      const payload = {
        dayOfWeek,
        slotType,
        startTime: padTimeForApi(startTime),
        endTime: padTimeForApi(endTime),
        capacityMax: parseInt(capacity, 10),
        active,
      };
      return template ? updateSlotTemplate(template.id, payload) : createSlotTemplate(payload);
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["adminSlotTemplates"] });
      toast.success(t("toast.slotTemplateSaved"));
      onOpenChange(false);
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.timeSlots.recurring.saveError"));
    },
  });

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    const cap = parseInt(capacity, 10);
    if (!Number.isFinite(cap) || cap < 1) {
      toast.error(t("backoffice.timeSlots.invalidCapacity"));
      return;
    }
    if (!(endTime > startTime)) {
      toast.error(t("backoffice.timeSlots.recurring.invalidRange"));
      return;
    }
    saveMutation.mutate();
  };

  const busy = saveMutation.isPending;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-md">
        <form onSubmit={handleSubmit}>
          <DialogHeader>
            <DialogTitle>
              {template
                ? t("backoffice.timeSlots.recurring.editTitle")
                : t("backoffice.timeSlots.recurring.createTitle")}
            </DialogTitle>
            <DialogDescription>{t("backoffice.timeSlots.recurring.formDescription")}</DialogDescription>
          </DialogHeader>

          <div className="grid gap-4 py-4">
            <div className="space-y-2">
              <Label>{t("backoffice.timeSlots.recurring.colDay")}</Label>
              <Select value={dayOfWeek} onValueChange={(v) => setDayOfWeek(v as DayOfWeek)} disabled={busy}>
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {DAYS_OF_WEEK.map((d) => (
                    <SelectItem key={d} value={d}>
                      {t(`backoffice.timeSlots.recurring.days.${d}`)}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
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
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-2">
                <Label htmlFor="tpl-start">{t("backoffice.timeSlots.fieldStartTime")}</Label>
                <Input
                  id="tpl-start"
                  type="time"
                  value={startTime}
                  onChange={(ev) => setStartTime(ev.target.value)}
                  disabled={busy}
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="tpl-end">{t("backoffice.timeSlots.fieldEndTime")}</Label>
                <Input
                  id="tpl-end"
                  type="time"
                  value={endTime}
                  onChange={(ev) => setEndTime(ev.target.value)}
                  disabled={busy}
                />
              </div>
            </div>
            <div className="space-y-2">
              <Label htmlFor="tpl-cap">{t("backoffice.timeSlots.fieldCapacity")}</Label>
              <Input
                id="tpl-cap"
                type="number"
                min={1}
                step={1}
                value={capacity}
                onChange={(ev) => setCapacity(ev.target.value)}
                disabled={busy}
              />
            </div>
            <div className="flex items-center justify-between rounded-lg border border-border px-3 py-2">
              <Label htmlFor="tpl-active" className="cursor-pointer">
                {t("backoffice.timeSlots.fieldActive")}
              </Label>
              <Switch id="tpl-active" checked={active} onCheckedChange={setActive} disabled={busy} />
            </div>
          </div>

          <DialogFooter className="gap-2 sm:gap-0">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)} disabled={busy}>
              {t("backoffice.timeSlots.cancel")}
            </Button>
            <Button type="submit" disabled={busy}>
              {busy ? t("backoffice.timeSlots.saving") : t("backoffice.timeSlots.save")}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
