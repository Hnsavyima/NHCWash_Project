import { useEffect, useMemo, useState } from "react";
import { ClipboardList, Truck, PackageCheck, Store } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useStaffOrders } from "@/hooks/useStaffOrders";
import { tCatalog } from "@/i18n/catalog";
import { ORDER_STATUS_CONFIG, orderClientDisplayName, orderDisplayTotal, orderServiceSummary } from "@/types";
import { isSameLocalCalendarDay } from "@/utils/orderMetrics";
import { isPriorityQueueOrder, needsStaffAction, normalizeOrderStatus } from "@/utils/orderStatus";
import { ApiError } from "@/lib/api";
import { Pagination } from "@/components/ui/pagination";

export default function EmployeeDashboard() {
  const { t } = useTranslation();
  const { data: orders = [], isLoading, error } = useStaffOrders();
  const [currentPage, setCurrentPage] = useState(1);

  const { stats, priorityOrders } = useMemo(() => {
    const today = new Date();
    const toProcess = orders.filter((o) => needsStaffAction(o.status)).length;
    const readyPickup = orders.filter((o) => normalizeOrderStatus(o.status) === "READY").length;
    const pickupsToday = orders.filter(
      (o) => isSameLocalCalendarDay(o.createdAt, today) && normalizeOrderStatus(o.status) !== "CANCELLED"
    ).length;
    const deliveriesToday = orders.filter((o) => {
      const s = normalizeOrderStatus(o.status);
      return s === "READY" || s === "DELIVERED";
    }).length;

    const statsRow = [
      {
        label: t("backoffice.employee.toProcessToday"),
        value: String(toProcess),
        icon: ClipboardList,
        color: "text-warning",
      },
      {
        label: t("backoffice.employee.pickupsToday"),
        value: String(pickupsToday),
        icon: Truck,
        color: "text-primary",
      },
      {
        label: t("backoffice.employee.deliveriesToday"),
        value: String(deliveriesToday),
        icon: PackageCheck,
        color: "text-info",
      },
      {
        label: t("backoffice.employee.readyInStore"),
        value: String(readyPickup),
        icon: Store,
        color: "text-success",
      },
    ];

    const priority = orders.filter((o) => isPriorityQueueOrder(o.status));

    return { stats: statsRow, priorityOrders: priority };
  }, [orders, t]);

  const sourceData = priorityOrders;

  useEffect(() => {
    setCurrentPage(1);
  }, [priorityOrders.length]);

  const ITEMS_PER_PAGE = 10;
  const totalPages = Math.ceil(sourceData.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(currentPage, totalPages || 1));
  const paginatedData = sourceData.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-2xl font-bold text-foreground">{t("backoffice.employee.dashboardTitle")}</h1>
        <p className="text-sm text-muted-foreground">{t("backoffice.employee.dashboardSub")}</p>
      </div>

      {error && (
        <p className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-sm text-destructive">
          {(error as ApiError).message}
        </p>
      )}

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {stats.map((stat) => (
          <div key={stat.label} className="rounded-xl border border-border bg-card p-5 shadow-card">
            <div className="flex items-center justify-between">
              <span className="text-sm text-muted-foreground">{stat.label}</span>
              <stat.icon className={`h-5 w-5 ${stat.color}`} />
            </div>
            <p className="mt-2 font-display text-2xl font-bold text-foreground">
              {isLoading ? "…" : stat.value}
            </p>
          </div>
        ))}
      </div>

      <div className="rounded-xl border border-border bg-card shadow-card">
        <div className="flex items-center justify-between border-b border-border px-6 py-4">
          <h3 className="font-display text-base font-semibold text-foreground">{t("backoffice.employee.priorityOrders")}</h3>
        </div>
        <div className="overflow-x-auto">
          {isLoading && (
            <div className="px-6 py-8 text-center text-sm text-muted-foreground">…</div>
          )}
          {!isLoading && priorityOrders.length === 0 && (
            <div className="px-6 py-8 text-center text-sm text-muted-foreground">{t("backoffice.employee.noPriority")}</div>
          )}
          {!isLoading && priorityOrders.length > 0 && (
            <table className="w-full">
              <thead>
                <tr className="border-b border-border text-left text-xs font-medium uppercase tracking-wider text-muted-foreground">
                  <th className="px-6 py-3">{t("backoffice.id")}</th>
                  <th className="px-6 py-3">{t("backoffice.client")}</th>
                  <th className="px-6 py-3">{t("backoffice.services")}</th>
                  <th className="px-6 py-3">{t("backoffice.total")}</th>
                  <th className="px-6 py-3">{t("backoffice.status")}</th>
                  <th className="px-6 py-3">{t("backoffice.actions")}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {paginatedData.map((order) => {
                  const statusCfg = ORDER_STATUS_CONFIG[order.status] ?? {
                    label: order.status,
                    color: "bg-muted text-muted-foreground",
                  };
                  return (
                    <tr key={order.id} className="transition-colors hover:bg-muted/50">
                      <td className="px-6 py-4 text-sm font-medium text-foreground">
                        CMD-{String(order.id).padStart(3, "0")}
                      </td>
                      <td className="px-6 py-4 text-sm text-foreground">{orderClientDisplayName(order)}</td>
                      <td className="px-6 py-4 text-sm text-muted-foreground">
                        {orderServiceSummary(order, (name) => tCatalog(t, name))}
                      </td>
                      <td className="px-6 py-4 text-sm font-medium text-foreground">
                        {orderDisplayTotal(order).toFixed(2)}€
                      </td>
                      <td className="px-6 py-4">
                        <span className={`inline-flex items-center whitespace-nowrap rounded-full px-3 py-1 text-xs font-medium ${statusCfg.color}`}>
                          {t(`status.${order.status}`, { defaultValue: order.status })}
                        </span>
                      </td>
                      <td className="px-6 py-4">
                        <button type="button" className="text-sm font-medium text-primary hover:underline">
                          {t("backoffice.view")}
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          )}
          {!isLoading && priorityOrders.length > 0 && totalPages > 1 ? (
            <div className="mt-4 border-t border-gray-100 px-4 pt-4 pb-2 dark:border-gray-800 sm:px-6">
              <Pagination
                className="border-t-0 bg-transparent"
                currentPage={page}
                totalPages={totalPages}
                onPageChange={setCurrentPage}
              />
            </div>
          ) : null}
        </div>
      </div>
    </div>
  );
}
