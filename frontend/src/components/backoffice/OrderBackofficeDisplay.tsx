import type { TFunction } from "i18next";
import { Banknote, CreditCard } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import type { OrderDto } from "@/types";
import { statusBadgeClass } from "@/types";

/** Logistical / fulfillment wording only — use for STATUT column (never {@code paymentStatus.*}). */
export function fulfillmentStatusLabel(t: TFunction, status: string): string {
  return t(`fulfillmentStatus.${status}`, { defaultValue: status });
}

/** Same absolute date-time pattern as {@link OrdersManagement}. */
export function formatOrderBackofficeDateTime(iso: string | null, locale: string): string {
  if (!iso) return "—";
  return new Date(iso).toLocaleString(locale, {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

/** Read-only fulfillment badge; label matches {@link OrdersManagement} fulfillment select (same i18n key). */
export function OrderFulfillmentBadge({ status, t }: { status: string; t: TFunction }) {
  return (
    <Badge className={`font-medium ${statusBadgeClass(status)}`}>{fulfillmentStatusLabel(t, status)}</Badge>
  );
}

function refundMethodIcon(method: string | null | undefined, t: TFunction) {
  const m = (method ?? "").toUpperCase();
  if (m === "STRIPE_API") {
    return <CreditCard className="h-4 w-4 shrink-0 text-muted-foreground" aria-hidden title={t("orderDetail.refundMethodStripeApi")} />;
  }
  const manualKey = m === "MANUAL_POS" ? "orderDetail.refundMethodManualPos" : "orderDetail.refundMethodManualCash";
  return <Banknote className="h-4 w-4 shrink-0 text-muted-foreground" aria-hidden title={t(manualKey)} />;
}

export function orderPaymentBadge(ps: string, t: TFunction) {
  const s = ps.toUpperCase();
  if (s === "SUCCEEDED") {
    return (
      <Badge className="bg-success/15 text-success hover:bg-success/20">
        {t("paymentStatus.SUCCEEDED")}
      </Badge>
    );
  }
  if (s === "PENDING") {
    return (
      <Badge className="bg-warning/15 text-warning hover:bg-warning/20">
        {t("paymentStatus.PENDING")}
      </Badge>
    );
  }
  if (s === "FAILED") {
    return <Badge variant="destructive">{t("paymentStatus.FAILED")}</Badge>;
  }
  if (s === "REFUNDED") {
    return <Badge variant="secondary">{t("paymentStatus.REFUNDED")}</Badge>;
  }
  return <Badge variant="secondary">{ps}</Badge>;
}

export function orderPaymentStatusCell(o: OrderDto, t: TFunction) {
  const ps = (o.paymentStatus ?? "").toUpperCase();
  const badge = orderPaymentBadge(o.paymentStatus ?? "", t);
  if (ps !== "REFUNDED") return badge;
  return (
    <div className="flex items-center gap-2">
      {badge}
      {refundMethodIcon(o.refundMethod, t)}
    </div>
  );
}
