import { useCallback, useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { Banknote, Camera, CheckCircle2, CreditCard, Eye, Loader2, Search } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import BackOfficeLayout, { useOrderScannerTrigger } from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Badge } from "@/components/ui/badge";
import { Label } from "@/components/ui/label";
import { RadioGroup, RadioGroupItem } from "@/components/ui/radio-group";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { ApiError } from "@/lib/api";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";
import { getStaffOrders, postAdminMarkOrderAsPaid, updateEmployeeOrderStatus } from "@/services/orders";
import { orderClientDisplayName, orderDisplayTotal, orderPublicReference, type OrderDto } from "@/types";
import { toast } from "@/components/ui/sonner";
import { Pagination } from "@/components/ui/pagination";
import { formatOrderBackofficeDateTime, orderPaymentStatusCell } from "@/components/backoffice/OrderBackofficeDisplay";
import { PAYMENT_STATUS_FILTER_REFUNDED } from "@/constants/staffOrderStatuses";
import { filterStaffOrders, distinctServiceNames } from "@/lib/staffOrderFilter";
import type { OrderPaymentMode } from "@/lib/orderPaymentMode";
import { useAuth } from "@/auth/AuthContext";
import { canRecordOnsitePayment } from "@/auth/roles";

/** Payment-mode filter options (aligned with {@link OrderPaymentMode}). */
const PAYMENT_MODE_OPTIONS: OrderPaymentMode[] = ["ONLINE", "CASH", "POS_TERMINAL", "UNPAID"];

/** Strict fulfillment enums for staff row + filter (no PAID — duplicates PROCESSING label in FR). */
const STATUS_OPTIONS = ["PENDING", "RECEIVED", "PROCESSING", "READY", "DELIVERED", "CANCELLED"] as const;

type FulfillmentStatusOption = (typeof STATUS_OPTIONS)[number];

function isFulfillmentStatusOption(code: string): code is FulfillmentStatusOption {
  return (STATUS_OPTIONS as readonly string[]).includes(code);
}

/** Radix Select value must match an item; backend PAID maps to PROCESSING in UI. */
function staffRowSelectValue(orderStatus: string): FulfillmentStatusOption {
  if (isFulfillmentStatusOption(orderStatus)) return orderStatus;
  if (orderStatus === "PAID") return "PROCESSING";
  return "PENDING";
}

function staffStatusOptionDisabled(statusOption: FulfillmentStatusOption, orderStatus: string): boolean {
  const currentKey = (orderStatus === "PAID" ? "PENDING" : orderStatus || "PENDING") as FulfillmentStatusOption;
  const currentIndex = STATUS_OPTIONS.indexOf(currentKey);
  const optionIndex = STATUS_OPTIONS.indexOf(statusOption);
  return statusOption !== "CANCELLED" && optionIndex < currentIndex;
}

function canMarkManualPaid(o: OrderDto): boolean {
  const ps = (o.paymentStatus ?? "").toUpperCase();
  if (o.status === "CANCELLED") return false;
  if (ps === "SUCCEEDED" || ps === "REFUNDED") return false;
  return true;
}

export default function OrdersManagement() {
  const { t, i18n } = useTranslation();
  const { user } = useAuth();
  const canRecordOnsite = canRecordOnsitePayment(user?.roles, user?.subRole);
  const queryClient = useQueryClient();
  const orderScanner = useOrderScannerTrigger();
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState<string>("ALL");
  const [dateFrom, setDateFrom] = useState("");
  const [dateTo, setDateTo] = useState("");
  const [serviceFilter, setServiceFilter] = useState<string>("ALL");
  const [paymentModeFilter, setPaymentModeFilter] = useState<string>("ALL");
  const [currentPage, setCurrentPage] = useState(1);
  const [updatingOrderId, setUpdatingOrderId] = useState<number | null>(null);
  const [markPaidTarget, setMarkPaidTarget] = useState<OrderDto | null>(null);
  const [markPaidMethod, setMarkPaidMethod] = useState<"CASH" | "POS_TERMINAL">("CASH");
  const [markPaidSubmitting, setMarkPaidSubmitting] = useState(false);

  const dateLocale = dateLocaleFromI18n(i18n.language);

  const {
    data: orders = [],
    isPending: loading,
    isError,
    error: queryError,
  } = useQuery({
    queryKey: ["staff-orders"],
    queryFn: getStaffOrders,
  });

  const error =
    isError && queryError
      ? queryError instanceof ApiError
        ? queryError.message
        : queryError instanceof Error
          ? queryError.message
          : t("backoffice.ordersManagement.noOrders")
      : null;

  const serviceOptions = useMemo(() => distinctServiceNames(orders), [orders]);

  const filteredOrders = useMemo(
    () =>
      filterStaffOrders(orders, {
        search,
        status: statusFilter,
        dateFrom: dateFrom || null,
        dateTo: dateTo || null,
        serviceName: serviceFilter,
        paymentMode: paymentModeFilter as "ALL" | OrderPaymentMode,
      }),
    [orders, search, statusFilter, dateFrom, dateTo, serviceFilter, paymentModeFilter],
  );

  const filtersActive =
    search !== "" ||
    statusFilter !== "ALL" ||
    dateFrom !== "" ||
    dateTo !== "" ||
    serviceFilter !== "ALL" ||
    paymentModeFilter !== "ALL";

  const resetFilters = () => {
    setSearch("");
    setStatusFilter("ALL");
    setDateFrom("");
    setDateTo("");
    setServiceFilter("ALL");
    setPaymentModeFilter("ALL");
  };

  useEffect(() => {
    setCurrentPage(1);
  }, [search, statusFilter, dateFrom, dateTo, serviceFilter, paymentModeFilter]);

  const ITEMS_PER_PAGE = 10;
  const totalPages = Math.ceil(filteredOrders.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(currentPage, totalPages || 1));
  const paginatedOrders = filteredOrders.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  const handleStatusChange = useCallback(
    async (order: OrderDto, newStatus: string) => {
      if (newStatus === order.status) return;
      setUpdatingOrderId(order.id);
      try {
        await updateEmployeeOrderStatus(order.id, newStatus);
        toast.success(t("toast.statusUpdated"));
        await queryClient.invalidateQueries({ queryKey: ["staff-orders"] });
        queryClient.invalidateQueries({ queryKey: ["orders"] });
        queryClient.invalidateQueries({ queryKey: ["order", order.id] });
      } catch (e) {
        toast.error(e instanceof ApiError ? e.message : t("toast.statusUpdateError"));
      } finally {
        setUpdatingOrderId(null);
      }
    },
    [queryClient, t]
  );

  const statusSelectDisabled = (o: OrderDto) =>
    updatingOrderId === o.id || o.status === "DELIVERED" || o.status === "CANCELLED";

  const confirmMarkPaid = useCallback(async () => {
    if (!markPaidTarget) return;
    setMarkPaidSubmitting(true);
    try {
      await postAdminMarkOrderAsPaid(markPaidTarget.id, markPaidMethod);
      toast.success(t("toast.markPaidSuccess"));
      setMarkPaidTarget(null);
      await queryClient.invalidateQueries({ queryKey: ["staff-orders"] });
      queryClient.invalidateQueries({ queryKey: ["orders"] });
      queryClient.invalidateQueries({ queryKey: ["order", markPaidTarget.id] });
      queryClient.invalidateQueries({ queryKey: ["staff-order", markPaidTarget.id] });
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : t("toast.markPaidError"));
    } finally {
      setMarkPaidSubmitting(false);
    }
  }, [markPaidTarget, markPaidMethod, queryClient, t]);

  return (
    <BackOfficeLayout>
      <div className="space-y-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div>
            <h1 className="font-display text-2xl font-bold text-foreground">{t("backoffice.ordersManagement.title")}</h1>
            <p className="text-sm text-muted-foreground">{t("backoffice.ordersManagement.subtitle")}</p>
          </div>
          {orderScanner ? (
            <Button type="button" variant="default" className="shrink-0 gap-2" onClick={() => orderScanner.openOrderScanner()}>
              <Camera className="h-4 w-4" aria-hidden />
              {t("backoffice.orderScanner.openButton")}
            </Button>
          ) : null}
        </div>

        <DataFetchState loading={loading} error={error} empty={false}>
          <>
            {!loading && !error && orders.length === 0 ? (
              <p className="py-14 text-center text-sm text-muted-foreground">{t("backoffice.ordersManagement.noOrders")}</p>
            ) : null}
            {!loading && !error && orders.length > 0 ? (
              <div className="flex flex-col gap-3 rounded-xl border border-border bg-card p-4 shadow-card">
                <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
                  <div className="relative max-w-md flex-1">
                    <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                    <Input
                      placeholder={t("backoffice.ordersManagement.searchPlaceholder")}
                      className="pl-10"
                      value={search}
                      onChange={(e) => setSearch(e.target.value)}
                      disabled={loading}
                    />
                  </div>
                  <Select value={statusFilter} onValueChange={setStatusFilter} disabled={loading}>
                    <SelectTrigger className="w-full sm:w-[220px]">
                      <SelectValue placeholder={t("backoffice.status")} />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="ALL">{t("backoffice.ordersManagement.filterAll")}</SelectItem>
                      {STATUS_OPTIONS.map((code) => (
                        <SelectItem key={code} value={code}>
                          {t(`status.${code}`, { defaultValue: code })}
                        </SelectItem>
                      ))}
                      <SelectItem value={PAYMENT_STATUS_FILTER_REFUNDED}>{t("paymentStatus.REFUNDED")}</SelectItem>
                    </SelectContent>
                  </Select>
                </div>
                <div className="flex flex-col flex-wrap gap-3 sm:flex-row sm:items-center">
                  <div className="flex items-center gap-2">
                    <Label htmlFor="orders-date-from" className="text-xs text-muted-foreground">
                      {t("backoffice.ordersManagement.filterDateFrom")}
                    </Label>
                    <Input
                      id="orders-date-from"
                      type="date"
                      className="w-[150px]"
                      value={dateFrom}
                      max={dateTo || undefined}
                      onChange={(e) => setDateFrom(e.target.value)}
                      disabled={loading}
                    />
                    <Label htmlFor="orders-date-to" className="text-xs text-muted-foreground">
                      {t("backoffice.ordersManagement.filterDateTo")}
                    </Label>
                    <Input
                      id="orders-date-to"
                      type="date"
                      className="w-[150px]"
                      value={dateTo}
                      min={dateFrom || undefined}
                      onChange={(e) => setDateTo(e.target.value)}
                      disabled={loading}
                    />
                  </div>
                  <Select value={serviceFilter} onValueChange={setServiceFilter} disabled={loading}>
                    <SelectTrigger className="w-full sm:w-[200px]">
                      <SelectValue placeholder={t("backoffice.ordersManagement.filterServicePlaceholder")} />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="ALL">{t("backoffice.ordersManagement.filterServicePlaceholder")}</SelectItem>
                      {serviceOptions.map((name) => (
                        <SelectItem key={name} value={name}>
                          {name}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Select value={paymentModeFilter} onValueChange={setPaymentModeFilter} disabled={loading}>
                    <SelectTrigger className="w-full sm:w-[200px]">
                      <SelectValue placeholder={t("backoffice.ordersManagement.filterPaymentPlaceholder")} />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="ALL">{t("backoffice.ordersManagement.filterPaymentPlaceholder")}</SelectItem>
                      {PAYMENT_MODE_OPTIONS.map((mode) => (
                        <SelectItem key={mode} value={mode}>
                          {t(`paymentMode.${mode}`)}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  {filtersActive && (
                    <Button type="button" variant="ghost" size="sm" onClick={resetFilters} disabled={loading}>
                      {t("backoffice.ordersManagement.resetFilters")}
                    </Button>
                  )}
                </div>
              </div>
            ) : null}

            {!loading && !error && orders.length > 0 && filteredOrders.length === 0 ? (
              <p className="py-14 text-center text-sm text-muted-foreground">{t("backoffice.ordersManagement.noMatches")}</p>
            ) : null}
            {!loading && !error && orders.length > 0 && filteredOrders.length > 0 ? (
              <div className="overflow-hidden rounded-xl border border-border bg-card shadow-card">
                <div className="overflow-x-auto">
                  <table className="w-full min-w-[960px] text-left text-sm">
                    <thead>
                      <tr className="border-b border-border bg-muted/40 text-xs font-medium uppercase tracking-wider text-muted-foreground">
                        <th className="px-6 py-3">{t("backoffice.ordersManagement.command")}</th>
                        <th className="px-6 py-3">{t("backoffice.client")}</th>
                        <th className="px-6 py-3">{t("backoffice.date")}</th>
                        <th className="px-6 py-3 min-w-[200px]">{t("backoffice.status")}</th>
                        <th className="px-6 py-3 text-right">{t("backoffice.total")}</th>
                        <th className="px-6 py-3">{t("backoffice.ordersManagement.payment")}</th>
                        <th className="px-6 py-3 text-right">{t("backoffice.actions")}</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-border">
                      {paginatedOrders.map((o) => {
                        const cmd = `CMD-${String(o.id).padStart(3, "0")}`;
                        return (
                          <tr key={o.id} className="transition-colors hover:bg-muted/30">
                            <td className="px-6 py-4 font-mono font-medium text-foreground">{cmd}</td>
                            <td className="px-6 py-4 text-foreground">{orderClientDisplayName(o)}</td>
                            <td className="whitespace-nowrap px-6 py-4 text-muted-foreground">
                              {formatOrderBackofficeDateTime(o.createdAt, dateLocale)}
                            </td>
                            <td className="px-6 py-4">
                              <div className="flex items-center gap-2">
                                {updatingOrderId === o.id ? (
                                  <Loader2 className="h-4 w-4 shrink-0 animate-spin text-muted-foreground" aria-hidden />
                                ) : null}
                                <Select
                                  value={staffRowSelectValue(o.status)}
                                  onValueChange={(v) => void handleStatusChange(o, v)}
                                  disabled={statusSelectDisabled(o)}
                                >
                                  <SelectTrigger
                                    className="h-9 w-full min-w-[180px] max-w-[240px] whitespace-nowrap border-border bg-background text-left font-normal"
                                    aria-label={t("backoffice.status")}
                                  >
                                    <SelectValue placeholder={t(`status.${staffRowSelectValue(o.status)}`, { defaultValue: o.status })} />
                                  </SelectTrigger>
                                  <SelectContent>
                                    {STATUS_OPTIONS.map((statusOption) => (
                                      <SelectItem
                                        key={statusOption}
                                        value={statusOption}
                                        disabled={staffStatusOptionDisabled(statusOption, o.status)}
                                      >
                                        {t(`status.${statusOption}`, { defaultValue: statusOption })}
                                      </SelectItem>
                                    ))}
                                  </SelectContent>
                                </Select>
                              </div>
                            </td>
                            <td className="px-6 py-4 text-right font-semibold tabular-nums">
                              {orderDisplayTotal(o).toFixed(2)} €
                            </td>
                            <td className="px-6 py-4">
                              <div className="flex flex-wrap items-center gap-2">
                                {orderPaymentStatusCell(o, t)}
                                {canMarkManualPaid(o) ? (
                                  <Button
                                    type="button"
                                    variant="outline"
                                    size="icon"
                                    className="h-8 w-8 shrink-0 border-emerald-600/40 text-emerald-700 hover:bg-emerald-50 dark:border-emerald-500/40 dark:text-emerald-400 dark:hover:bg-emerald-950/40"
                                    aria-label={t("backoffice.ordersManagement.markPaidAria")}
                                    disabled={markPaidSubmitting || !canRecordOnsite}
                                    title={!canRecordOnsite ? t("backoffice.staffOrderDetail.onsiteReceptionOnly") : undefined}
                                    onClick={() => {
                                      setMarkPaidMethod("CASH");
                                      setMarkPaidTarget(o);
                                    }}
                                  >
                                    <CheckCircle2 className="h-4 w-4" aria-hidden />
                                  </Button>
                                ) : null}
                              </div>
                            </td>
                            <td className="px-6 py-4 text-right">
                              <Button variant="outline" size="sm" className="gap-1.5" asChild>
                                <Link to={`/backoffice/orders/${o.id}`}>
                                  <Eye className="h-4 w-4" />
                                  {t("backoffice.view")}
                                </Link>
                              </Button>
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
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
              </div>
            ) : null}
          </>
        </DataFetchState>

        <Dialog
          open={markPaidTarget != null}
          onOpenChange={(open) => {
            if (!open && markPaidSubmitting) return;
            if (!open) setMarkPaidTarget(null);
          }}
        >
          <DialogContent className="sm:max-w-md" onPointerDownOutside={(e) => markPaidSubmitting && e.preventDefault()}>
            <DialogHeader>
              <DialogTitle>{t("backoffice.ordersManagement.markPaidModalTitle")}</DialogTitle>
              <DialogDescription>
                {markPaidTarget
                  ? t("backoffice.ordersManagement.markPaidModalBody", {
                      orderRef: orderPublicReference(markPaidTarget.id),
                    })
                  : null}
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-3 py-2">
              <Label className="text-sm font-medium text-foreground">{t("backoffice.ordersManagement.markPaidMethodSection")}</Label>
              <RadioGroup
                value={markPaidMethod}
                onValueChange={(v) => setMarkPaidMethod(v as "CASH" | "POS_TERMINAL")}
                className="grid gap-2"
              >
                <div className="flex items-center space-x-2 rounded-lg border border-border p-3">
                  <RadioGroupItem value="CASH" id="mark-paid-cash" />
                  <Label htmlFor="mark-paid-cash" className="cursor-pointer font-normal">
                    {t("backoffice.ordersManagement.markPaidMethodCash")}
                  </Label>
                </div>
                <div className="flex items-center space-x-2 rounded-lg border border-border p-3">
                  <RadioGroupItem value="POS_TERMINAL" id="mark-paid-terminal" />
                  <Label htmlFor="mark-paid-terminal" className="cursor-pointer font-normal">
                    {t("backoffice.ordersManagement.markPaidMethodTerminal")}
                  </Label>
                </div>
              </RadioGroup>
            </div>
            <DialogFooter className="gap-2 sm:gap-0">
              <Button type="button" variant="ghost" disabled={markPaidSubmitting} onClick={() => setMarkPaidTarget(null)}>
                {t("backoffice.rescheduleModal.cancel")}
              </Button>
              <Button
                type="button"
                className="border-emerald-600/30 bg-emerald-600 text-primary-foreground hover:bg-emerald-700"
                disabled={markPaidSubmitting}
                onClick={() => void confirmMarkPaid()}
              >
                {markPaidSubmitting ? <Loader2 className="mr-2 h-4 w-4 animate-spin" aria-hidden /> : null}
                {t("backoffice.ordersManagement.markPaidConfirm")}
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
      </div>
    </BackOfficeLayout>
  );
}
