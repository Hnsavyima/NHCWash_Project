import { useCallback, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, Banknote, CreditCard, Loader2, Package, Undo2 } from "lucide-react";
import { useTranslation } from "react-i18next";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { getStaffOrderById, markOrderAsPaidManually, postStaffOrderRefund } from "@/services/orders";
import {
  orderClientDisplayName,
  orderComputedSubtotal,
  orderDisplayTotal,
  orderItemDisplayName,
  orderLineSubtotal,
  statusBadgeClass,
} from "@/types";
import { ApiError } from "@/lib/api";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";
import { orderPaymentModeLabel } from "@/lib/orderPaymentMode";
import { toast } from "@/components/ui/sonner";
import { Textarea } from "@/components/ui/textarea";
import { useAuth } from "@/auth/AuthContext";
import { canRecordOnsitePayment } from "@/auth/roles";

const staffOrderQueryKey = (id: number) => ["staff-order", id] as const;

export default function StaffOrderDetailPage() {
  const { id } = useParams();
  const orderId = Number(id);
  const { t, i18n } = useTranslation();
  const queryClient = useQueryClient();
  const formatDate = useCallback((iso: string | null) => {
    if (!iso) return "—";
    return new Date(iso).toLocaleString(dateLocaleFromI18n(i18n.language), {
      day: "2-digit",
      month: "short",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    });
  }, [i18n.language]);
  const [modalOpen, setModalOpen] = useState(false);
  const [payLoading, setPayLoading] = useState(false);
  const [refundOpen, setRefundOpen] = useState(false);
  const [refundNote, setRefundNote] = useState("");
  const [refundLoading, setRefundLoading] = useState(false);

  const lang = (i18n.language || "fr").slice(0, 2);
  const { data: order, isLoading, error } = useQuery({
    queryKey: [...staffOrderQueryKey(orderId), lang],
    queryFn: () => getStaffOrderById(orderId, lang),
    enabled: Number.isFinite(orderId),
  });

  const paymentOk = order?.paymentStatus?.toUpperCase() === "SUCCEEDED";
  const isRefunded = order?.paymentStatus?.toUpperCase() === "REFUNDED";
  const isManualPaid =
    order?.paymentMethod === "CASH" || order?.paymentMethod === "POS_TERMINAL";
  const { user } = useAuth();
  const canRecordOnsite = canRecordOnsitePayment(user?.roles, user?.subRole);
  const canCollect = Boolean(order && order.status !== "CANCELLED" && !paymentOk);
  const canRefund = Boolean(order && paymentOk && !isRefunded);

  const handleManualPay = useCallback(
    async (method: "CASH" | "POS_TERMINAL") => {
      if (!Number.isFinite(orderId)) return;
      setPayLoading(true);
      try {
        await markOrderAsPaidManually(orderId, method);
        toast.success(t("toast.paymentRecorded", { defaultValue: "Paiement enregistré avec succès" }));
        await queryClient.invalidateQueries({ queryKey: staffOrderQueryKey(orderId) });
        await queryClient.invalidateQueries({ queryKey: ["staff-orders"] });
        queryClient.invalidateQueries({ queryKey: ["order", orderId] });
        setModalOpen(false);
      } catch (e) {
        toast.error(e instanceof ApiError ? e.message : t("auth.errorGeneric"));
      } finally {
        setPayLoading(false);
      }
    },
    [orderId, queryClient, t]
  );

  const handleRefundConfirm = useCallback(async () => {
    if (!Number.isFinite(orderId)) return;
    const manual =
      order?.paymentMethod === "CASH" || order?.paymentMethod === "POS_TERMINAL";
    setRefundLoading(true);
    try {
      await postStaffOrderRefund(orderId, manual ? refundNote : undefined);
      toast.success(t("backoffice.staffOrderDetail.refundSuccess"));
      setRefundOpen(false);
      setRefundNote("");
      await queryClient.invalidateQueries({ queryKey: staffOrderQueryKey(orderId) });
      await queryClient.invalidateQueries({ queryKey: ["staff-orders"] });
      queryClient.invalidateQueries({ queryKey: ["order", orderId] });
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : t("auth.errorGeneric"));
    } finally {
      setRefundLoading(false);
    }
  }, [orderId, order, refundNote, queryClient, t]);

  if (!Number.isFinite(orderId)) {
    return (
      <BackOfficeLayout>
        <div className="flex flex-col items-center justify-center py-20 text-center">
          <Package className="h-16 w-16 text-muted-foreground/50" />
          <h2 className="mt-4 font-display text-xl font-bold text-foreground">{t("backoffice.staffOrderDetail.notFound")}</h2>
          <Button variant="link" asChild className="mt-2">
            <Link to="/backoffice/orders">{t("backoffice.staffOrderDetail.backToList")}</Link>
          </Button>
        </div>
      </BackOfficeLayout>
    );
  }

  if (isLoading) {
    return (
      <BackOfficeLayout>
        <div className="flex justify-center py-16 text-muted-foreground">
          <Loader2 className="h-8 w-8 animate-spin" aria-hidden />
        </div>
      </BackOfficeLayout>
    );
  }

  if (error || !order) {
    return (
      <BackOfficeLayout>
        <div className="flex flex-col items-center justify-center py-20 text-center">
          <Package className="h-16 w-16 text-muted-foreground/50" />
          <h2 className="mt-4 font-display text-xl font-bold text-foreground">{t("backoffice.staffOrderDetail.notFound")}</h2>
          <p className="mt-2 text-sm text-destructive">{(error as Error)?.message}</p>
          <Button variant="link" asChild className="mt-2">
            <Link to="/backoffice/orders">{t("backoffice.staffOrderDetail.backToList")}</Link>
          </Button>
        </div>
      </BackOfficeLayout>
    );
  }

  const badgeClass = statusBadgeClass(order.status);
  const subtotal = orderComputedSubtotal(order);
  const total = orderDisplayTotal(order);

  return (
    <BackOfficeLayout>
      <div className="mx-auto w-full max-w-3xl space-y-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="flex items-center gap-4">
            <Button variant="outline" size="icon" asChild>
              <Link to="/backoffice/orders" aria-label={t("backoffice.staffOrderDetail.backToList")}>
                <ArrowLeft className="h-4 w-4" />
              </Link>
            </Button>
            <div>
              <h1 className="font-display text-xl font-bold text-foreground">
                CMD-{String(order.id).padStart(3, "0")}
              </h1>
              <p className="text-sm text-muted-foreground">{formatDate(order.createdAt)}</p>
              <p className="text-sm text-muted-foreground">
                {t("backoffice.client")}: {orderClientDisplayName(order)}
              </p>
              {paymentOk && order.paymentMethod ? (
                <p className="text-xs text-muted-foreground">
                  {t("backoffice.staffOrderDetail.paymentMethod")}: {orderPaymentModeLabel(t, order)}
                </p>
              ) : null}
            </div>
          </div>
          <div className="flex flex-col items-end gap-2">
            <span className={`inline-flex items-center rounded-full px-3 py-1 text-sm font-medium ${badgeClass}`}>
              {t(`status.${order.status}`, { defaultValue: order.status })}
            </span>
            <span className="inline-flex items-center rounded-full bg-muted px-3 py-1 text-xs font-medium text-foreground">
              {order.fulfillmentMode === "IN_STORE"
                ? t("newOrder.fulfillmentStoreTitle")
                : t("newOrder.fulfillmentHomeTitle")}
            </span>
          </div>
        </div>

        {isRefunded ? (
          <div className="rounded-xl border border-destructive/25 bg-muted/50 p-5 shadow-sm dark:border-destructive/30 dark:bg-destructive/10">
            <h3 className="mb-3 font-display text-sm font-semibold text-foreground">{t("orderDetail.refundInfoTitle")}</h3>
            <dl className="space-y-2 text-sm">
              <div className="flex flex-col gap-0.5 sm:flex-row sm:justify-between">
                <dt className="text-muted-foreground">{t("orderDetail.refundDateLabel")}</dt>
                <dd className="font-medium text-foreground">{formatDate(order.refundDate ?? null)}</dd>
              </div>
              <div className="flex flex-col gap-0.5 sm:flex-row sm:justify-between">
                <dt className="text-muted-foreground">{t("orderDetail.refundMethodLabel")}</dt>
                <dd className="font-medium text-foreground">
                  {order.refundMethod === "STRIPE_API"
                    ? t("orderDetail.refundMethodStripeApi")
                    : order.refundMethod === "MANUAL_CASH"
                      ? t("orderDetail.refundMethodManualCash")
                      : order.refundMethod === "MANUAL_POS"
                        ? t("orderDetail.refundMethodManualPos")
                        : order.refundMethod ?? "—"}
                </dd>
              </div>
              <div className="flex flex-col gap-0.5 sm:flex-row sm:justify-between">
                <dt className="text-muted-foreground">{t("orderDetail.refundReferenceLabel")}</dt>
                <dd className="break-all font-mono text-xs font-medium text-foreground">{order.refundReference ?? "—"}</dd>
              </div>
            </dl>
          </div>
        ) : null}

        <div className="rounded-xl border border-border bg-card p-6 shadow-card">
          <h3 className="mb-4 font-display text-sm font-semibold text-foreground">{t("orderDetail.itemsTitle")}</h3>
          <div className="space-y-3">
            {order.items.map((item, idx) => (
              <div key={`${item.serviceName}-${idx}`} className="flex items-center justify-between rounded-lg border border-border p-3">
                <div>
                  <p className="text-sm font-medium text-foreground">
                    {orderItemDisplayName(item) || "—"}
                  </p>
                  <p className="text-xs text-muted-foreground">
                    {t("orders.quantity")} : {item.quantity}
                  </p>
                </div>
                <span className="text-sm font-semibold text-foreground">{orderLineSubtotal(item).toFixed(2)} €</span>
              </div>
            ))}
          </div>
          <div className="mt-4 flex flex-col gap-3 border-t border-border pt-4 sm:flex-row sm:items-end sm:justify-between">
            <div className="space-y-1 font-display">
              <div className="flex items-center justify-between gap-8 text-sm">
                <span className="font-semibold text-foreground">{t("orders.estimatedTotal")}</span>
                <span className="tabular-nums text-foreground">{subtotal.toFixed(2)} €</span>
              </div>
              <div className="flex items-center justify-between gap-8">
                <span className="font-semibold text-foreground">{t("orders.finalTotal")}</span>
                <span className="text-lg font-bold text-accent tabular-nums">{total.toFixed(2)} €</span>
              </div>
            </div>
            <div className="flex w-full flex-col gap-2 sm:ml-auto sm:w-auto sm:flex-row sm:justify-end">
              {canCollect ? (
                <div className="flex w-full flex-col gap-1 sm:w-auto">
                  <Button
                    type="button"
                    size="lg"
                    className="w-full shrink-0 sm:w-auto"
                    disabled={!canRecordOnsite}
                    title={!canRecordOnsite ? t("backoffice.staffOrderDetail.onsiteReceptionOnly") : undefined}
                    onClick={() => setModalOpen(true)}
                  >
                    {t("backoffice.staffOrderDetail.collectPayment")}
                  </Button>
                  {!canRecordOnsite && (
                    <p className="text-xs text-muted-foreground">
                      {t("backoffice.staffOrderDetail.onsiteReceptionOnly")}
                    </p>
                  )}
                </div>
              ) : null}
              {canRefund ? (
                <Button
                  type="button"
                  size="lg"
                  variant="outline"
                  className="w-full shrink-0 border-destructive/30 text-destructive hover:bg-destructive/10 sm:w-auto"
                  onClick={() => {
                    setRefundNote("");
                    setRefundOpen(true);
                  }}
                >
                  <Undo2 className="mr-2 h-4 w-4" aria-hidden />
                  {t("backoffice.staffOrderDetail.refundButton")}
                </Button>
              ) : null}
            </div>
          </div>
        </div>

        {order.instructions ? (
          <div className="rounded-xl border border-border bg-card p-6 shadow-card">
            <h3 className="mb-2 font-display text-sm font-semibold text-foreground">{t("orderDetail.instructionsTitle")}</h3>
            <p className="text-sm text-muted-foreground">{order.instructions}</p>
          </div>
        ) : null}
      </div>

      <Dialog
        open={refundOpen}
        onOpenChange={(open) => {
          if (!open && refundLoading) return;
          setRefundOpen(open);
          if (!open) setRefundNote("");
        }}
      >
        <DialogContent className="sm:max-w-md" onPointerDownOutside={(e) => refundLoading && e.preventDefault()}>
          <DialogHeader>
            <DialogTitle>{t("backoffice.staffOrderDetail.refundModalTitle")}</DialogTitle>
            <DialogDescription>
              {isManualPaid
                ? t("backoffice.staffOrderDetail.refundModalManualHint")
                : t("backoffice.staffOrderDetail.refundModalStripeHint")}
            </DialogDescription>
          </DialogHeader>
          {isManualPaid ? (
            <Textarea
              value={refundNote}
              onChange={(e) => setRefundNote(e.target.value)}
              placeholder={t("backoffice.staffOrderDetail.refundNotePlaceholder")}
              rows={3}
              className="resize-none"
            />
          ) : null}
          <DialogFooter className="gap-2 sm:gap-0">
            <Button type="button" variant="ghost" disabled={refundLoading} onClick={() => setRefundOpen(false)}>
              {t("backoffice.rescheduleModal.cancel")}
            </Button>
            <Button type="button" variant="destructive" disabled={refundLoading} onClick={() => void handleRefundConfirm()}>
              {refundLoading ? <Loader2 className="mr-2 h-4 w-4 animate-spin" /> : null}
              {t("backoffice.staffOrderDetail.refundConfirm")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Dialog
        open={modalOpen}
        onOpenChange={(open) => {
          if (!open && payLoading) return;
          setModalOpen(open);
        }}
      >
        <DialogContent className="sm:max-w-md" onPointerDownOutside={(e) => payLoading && e.preventDefault()}>
          <DialogHeader>
            <DialogTitle>{t("backoffice.staffOrderDetail.collectModalTitle")}</DialogTitle>
            <DialogDescription>{t("backoffice.staffOrderDetail.collectModalHint")}</DialogDescription>
          </DialogHeader>
          <div className="grid gap-3 sm:grid-cols-2">
            <Button
              type="button"
              variant="outline"
              className="h-auto flex-col gap-2 py-6"
              disabled={payLoading}
              onClick={() => void handleManualPay("CASH")}
            >
              {payLoading ? <Loader2 className="h-8 w-8 animate-spin" aria-hidden /> : <Banknote className="h-8 w-8" aria-hidden />}
              {t("backoffice.staffOrderDetail.cash")}
            </Button>
            <Button
              type="button"
              variant="outline"
              className="h-auto flex-col gap-2 py-6"
              disabled={payLoading}
              onClick={() => void handleManualPay("POS_TERMINAL")}
            >
              {payLoading ? <Loader2 className="h-8 w-8 animate-spin" aria-hidden /> : <CreditCard className="h-8 w-8" aria-hidden />}
              {t("backoffice.staffOrderDetail.terminal")}
            </Button>
          </div>
          <DialogFooter>
            <Button type="button" variant="ghost" disabled={payLoading} onClick={() => setModalOpen(false)}>
              {t("backoffice.rescheduleModal.cancel")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </BackOfficeLayout>
  );
}
