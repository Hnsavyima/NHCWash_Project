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
import type { PricingUnit, ServiceCategoryDto, ServiceDto, ServiceUpsertPayload } from "@/types";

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
  const [pricingUnit, setPricingUnit] = useState<PricingUnit>("PER_ITEM");
  const [minQuantity, setMinQuantity] = useState("");
  const EMPTY_TR = { en: "", nl: "", de: "" };
  const [nameTr, setNameTr] = useState<Record<"en" | "nl" | "de", string>>(EMPTY_TR);
  const [descTr, setDescTr] = useState<Record<"en" | "nl" | "de", string>>(EMPTY_TR);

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
      setPricingUnit(service.pricingUnit ?? "PER_ITEM");
      setMinQuantity(service.minQuantity != null ? String(service.minQuantity) : "");
      setNameTr({
        en: service.nameTranslations?.en ?? "",
        nl: service.nameTranslations?.nl ?? "",
        de: service.nameTranslations?.de ?? "",
      });
      setDescTr({
        en: service.descriptionTranslations?.en ?? "",
        nl: service.descriptionTranslations?.nl ?? "",
        de: service.descriptionTranslations?.de ?? "",
      });
    } else {
      setName("");
      setDescription("");
      setBasePrice("0");
      setCategoryId(categories[0]?.id ?? "");
      setEstimatedDelayHours("24");
      setActive(true);
      setPricingUnit("PER_ITEM");
      setMinQuantity("");
      setNameTr(EMPTY_TR);
      setDescTr(EMPTY_TR);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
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
    // FLAT services have no minimum; otherwise an empty field means "no minimum".
    const minParsed = parseInt(minQuantity, 10);
    const minQuantityValue =
      pricingUnit === "FLAT" || !Number.isFinite(minParsed) || minParsed < 1 ? null : minParsed;
    const toMap = (o: Record<"en" | "nl" | "de", string>): Record<string, string> | null => {
      const m: Record<string, string> = {};
      (["en", "nl", "de"] as const).forEach((k) => {
        if (o[k].trim()) m[k] = o[k].trim();
      });
      return Object.keys(m).length ? m : null;
    };
    const payload: ServiceUpsertPayload = {
      name: trimmed.slice(0, 120),
      description: description.trim() || null,
      basePrice: Math.round(priceNum * 100) / 100,
      categoryId: Number(categoryId),
      estimatedDelayHours: Number.isFinite(delayParsed) && delayParsed >= 0 ? delayParsed : 24,
      active,
      pricingUnit,
      minQuantity: minQuantityValue,
      nameTranslations: toMap(nameTr),
      descriptionTranslations: toMap(descTr),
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
            <div className="space-y-2 rounded-lg border border-border/70 p-3">
              <Label className="text-xs text-muted-foreground">
                {t("backoffice.servicesTariffs.nameTranslationsLabel")}
              </Label>
              <div className="grid grid-cols-3 gap-2">
                {(["en", "nl", "de"] as const).map((lg) => (
                  <Input
                    key={lg}
                    aria-label={`${t("backoffice.servicesTariffs.fieldName")} ${lg.toUpperCase()}`}
                    placeholder={lg.toUpperCase()}
                    value={nameTr[lg]}
                    onChange={(ev) => setNameTr((p) => ({ ...p, [lg]: ev.target.value }))}
                    maxLength={120}
                    disabled={busy}
                    autoComplete="off"
                  />
                ))}
              </div>
              <p className="text-xs text-muted-foreground">{t("backoffice.servicesTariffs.translationsOptional")}</p>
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
            <div className="grid grid-cols-2 gap-4">
              <div className="space-y-2">
                <Label>{t("backoffice.servicesTariffs.fieldPricingUnit")}</Label>
                <Select
                  value={pricingUnit}
                  onValueChange={(v) => setPricingUnit(v as PricingUnit)}
                  disabled={busy}
                >
                  <SelectTrigger>
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="PER_KG">{t("backoffice.servicesTariffs.unitPerKg")}</SelectItem>
                    <SelectItem value="PER_ITEM">{t("backoffice.servicesTariffs.unitPerItem")}</SelectItem>
                    <SelectItem value="FLAT">{t("backoffice.servicesTariffs.unitFlat")}</SelectItem>
                  </SelectContent>
                </Select>
              </div>
              <div className="space-y-2">
                <Label htmlFor="svc-modal-minqty">{t("backoffice.servicesTariffs.fieldMinQuantity")}</Label>
                <Input
                  id="svc-modal-minqty"
                  type="number"
                  min={1}
                  step={1}
                  value={pricingUnit === "FLAT" ? "" : minQuantity}
                  onChange={(ev) => setMinQuantity(ev.target.value)}
                  disabled={busy || pricingUnit === "FLAT"}
                />
                <p className="text-xs text-muted-foreground">{t("backoffice.servicesTariffs.minQuantityHint")}</p>
              </div>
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
            <div className="space-y-2 rounded-lg border border-border/70 p-3">
              <Label className="text-xs text-muted-foreground">
                {t("backoffice.servicesTariffs.descTranslationsLabel")}
              </Label>
              {(["en", "nl", "de"] as const).map((lg) => (
                <Textarea
                  key={lg}
                  aria-label={`${t("backoffice.servicesTariffs.fieldDescription")} ${lg.toUpperCase()}`}
                  placeholder={lg.toUpperCase()}
                  value={descTr[lg]}
                  onChange={(ev) => setDescTr((p) => ({ ...p, [lg]: ev.target.value }))}
                  rows={2}
                  disabled={busy}
                />
              ))}
              <p className="text-xs text-muted-foreground">{t("backoffice.servicesTariffs.translationsOptional")}</p>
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
