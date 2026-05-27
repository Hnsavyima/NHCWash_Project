import { type FormEvent, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { toast } from "@/components/ui/sonner";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { Textarea } from "@/components/ui/textarea";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { ApiError } from "@/lib/api";
import { createAdminService, updateAdminService } from "@/services/adminServices";
import type { ServiceCategoryDto, ServiceDto, ServiceUpsertPayload } from "@/types";

export type ServiceModalProps = {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  /** `null` = create */
  service: ServiceDto | null;
  categories: ServiceCategoryDto[];
  lang: string;
};

export function ServiceModal({ open, onOpenChange, service, categories, lang }: ServiceModalProps) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [name, setName] = useState("");
  const [description, setDescription] = useState("");
  const [basePrice, setBasePrice] = useState("");
  const [categoryId, setCategoryId] = useState<number | "">("");
  const [estimatedDelayHours, setEstimatedDelayHours] = useState("24");
  const [active, setActive] = useState(true);

  useEffect(() => {
    if (!open) return;
    if (service) {
      setName(service.name ?? "");
      setDescription(service.description ?? "");
      setBasePrice(
        service.price != null && Number.isFinite(service.price) ? String(service.price) : "0",
      );
      setCategoryId(
        service.categoryId != null && Number.isFinite(service.categoryId)
          ? service.categoryId
          : categories[0]?.id ?? "",
      );
      setEstimatedDelayHours(
        service.estimatedDelayHours != null ? String(service.estimatedDelayHours) : "24",
      );
      setActive(service.active !== false);
    } else {
      setName("");
      setDescription("");
      setBasePrice("0");
      setCategoryId(categories[0]?.id ?? "");
      setEstimatedDelayHours("24");
      setActive(true);
    }
  }, [open, service, categories]);

  const saveMutation = useMutation({
    mutationFn: async (payload: ServiceUpsertPayload) => {
      if (service) {
        return updateAdminService(service.id, payload, lang);
      }
      return createAdminService(payload, lang);
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["adminServices"] });
      toast.success(t("toast.catalogUpdated"));
      onOpenChange(false);
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.servicesTariffs.saveError"));
    },
  });

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    const trimmed = name.trim();
    if (!trimmed) {
      toast.error(t("backoffice.servicesTariffs.validationName"));
      return;
    }
    const priceNum = parseFloat(basePrice.replace(",", "."));
    if (!Number.isFinite(priceNum) || priceNum < 0) {
      toast.error(t("backoffice.servicesTariffs.validationPrice"));
      return;
    }
    if (categoryId === "" || categoryId == null) {
      toast.error(t("backoffice.servicesTariffs.validationCategory"));
      return;
    }
    const delayParsed = parseInt(estimatedDelayHours, 10);
    const payload: ServiceUpsertPayload = {
      name: trimmed.slice(0, 120),
      description: description.trim() || null,
      basePrice: Math.round(priceNum * 100) / 100,
      categoryId: Number(categoryId),
      estimatedDelayHours: Number.isFinite(delayParsed) && delayParsed >= 0 ? delayParsed : 24,
      active,
    };
    saveMutation.mutate(payload);
  };

  const isEdit = service != null;
  const busy = saveMutation.isPending;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-lg">
        <form onSubmit={handleSubmit}>
          <DialogHeader>
            <DialogTitle>
              {isEdit
                ? t("backoffice.servicesTariffs.modalEditTitle")
                : t("backoffice.servicesTariffs.modalCreateTitle")}
            </DialogTitle>
            <DialogDescription>{t("backoffice.servicesTariffs.modalDescription")}</DialogDescription>
          </DialogHeader>

          <div className="grid gap-4 py-4">
            <div className="space-y-2">
              <Label htmlFor="svc-modal-name">{t("backoffice.servicesTariffs.fieldName")}</Label>
              <Input
                id="svc-modal-name"
                value={name}
                onChange={(ev) => setName(ev.target.value)}
                maxLength={120}
                disabled={busy}
                autoComplete="off"
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="svc-modal-price">{t("backoffice.servicesTariffs.fieldPrice")}</Label>
              <Input
                id="svc-modal-price"
                type="number"
                inputMode="decimal"
                min={0}
                step={0.01}
                value={basePrice}
                onChange={(ev) => setBasePrice(ev.target.value)}
                disabled={busy}
              />
            </div>
            <div className="space-y-2">
              <Label>{t("backoffice.servicesTariffs.fieldCategory")}</Label>
              <Select
                value={categoryId === "" ? undefined : String(categoryId)}
                onValueChange={(v) => setCategoryId(Number(v))}
                disabled={busy || categories.length === 0}
              >
                <SelectTrigger>
                  <SelectValue placeholder={t("backoffice.servicesTariffs.categoryPlaceholder")} />
                </SelectTrigger>
                <SelectContent>
                  {categories.map((c) => (
                    <SelectItem key={c.id} value={String(c.id)}>
                      {c.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-2">
              <Label htmlFor="svc-modal-delay">{t("backoffice.servicesTariffs.fieldDelayHours")}</Label>
              <Input
                id="svc-modal-delay"
                type="number"
                min={0}
                step={1}
                value={estimatedDelayHours}
                onChange={(ev) => setEstimatedDelayHours(ev.target.value)}
                disabled={busy}
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="svc-modal-desc">{t("backoffice.servicesTariffs.fieldDescription")}</Label>
              <Textarea
                id="svc-modal-desc"
                value={description}
                onChange={(ev) => setDescription(ev.target.value)}
                rows={3}
                disabled={busy}
              />
            </div>
            <div className="flex items-center justify-between rounded-lg border border-border px-3 py-2">
              <Label htmlFor="svc-modal-active" className="cursor-pointer">
                {t("backoffice.servicesTariffs.fieldActive")}
              </Label>
              <Switch id="svc-modal-active" checked={active} onCheckedChange={setActive} disabled={busy} />
            </div>
          </div>

          <DialogFooter className="gap-2 sm:gap-0">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)} disabled={busy}>
              {t("backoffice.servicesTariffs.cancel")}
            </Button>
            <Button type="submit" disabled={busy || categories.length === 0}>
              {busy ? t("backoffice.servicesTariffs.saving") : t("backoffice.servicesTariffs.save")}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
