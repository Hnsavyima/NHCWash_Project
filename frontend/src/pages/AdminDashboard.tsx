import { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { Package, Clock, CheckCircle, TrendingUp, Eye } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useStaffOrders } from "@/hooks/useStaffOrders";
import { tCatalog } from "@/i18n/catalog";
import {
  formatOrderBackofficeDateTime,
  OrderFulfillmentBadge,
  orderPaymentStatusCell,
} from "@/components/backoffice/OrderBackofficeDisplay";
import { Button } from "@/components/ui/button";
import { Pagination } from "@/components/ui/pagination";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";
import { ApiError } from "@/lib/api";
import type { OrderDto } from "@/types";
import { orderClientDisplayName, orderDisplayTotal, orderServiceSummary } from "@/types";
import { isSameLocalCalendarDay } from "@/utils/orderMetrics";
import { isPaidForRevenue, normalizeOrderStatus } from "@/utils/orderStatus";

/** Dashboard tabs: `value` must match backend {@link OrderDto#status} (never a translated label). */
const ORDER_TABS = [
  { label: "Tous", value: "ALL" },
  { label: "En attente", value: "PENDING" },
  { label: "Reçue", value: "RECEIVED" },
  { label: "En traitement", value: "PROCESSING" },
  { label: "Prête", value: "READY" },
  { label: "Livrée", value: "DELIVERED" },
  { label: "Annulée", value: "CANCELLED" },
] as const;

function matchesDashboardFulfillmentFilter(order: OrderDto, activeFilter: string): boolean {
  if (activeFilter === "ALL") return true;

  const normalizedOrder = normalizeOrderStatus(order.status);
  const normalizedFilter = normalizeOrderStatus(activeFilter);

  if (normalizedFilter === "PROCESSING") {
    return normalizedOrder === "PROCESSING" || normalizedOrder === "PAID";
  }

  return normalizedOrder === normalizedFilter;
}

export default function AdminDashboard() {
  const { t, i18n } = useTranslation();
  const { data: orders = [], isLoading, error } = useStaffOrders();
  const [activeFilter, setActiveFilter] = useState<(typeof ORDER_TABS)[number]["value"]>("ALL");
  const [currentPage, setCurrentPage] = useState(1);
  const dateLocale = dateLocaleFromI18n(i18n.language);

  const { stats, recentOrders } = useMemo(() => {
    const today = new Date();
    const ordersToday = orders.filter((o) => isSameLocalCalendarDay(o.createdAt, today));
    const pending = orders.filter((o) => ["PENDING", "RECEIVED"].includes(normalizeOrderStatus(o.status)));
    const completed = orders.filter((o) => normalizeOrderStatus(o.status) === "DELIVERED");
    const paidToday = ordersToday.filter((o) => isPaidForRevenue(o));
    let dailyRevenue = paidToday.reduce((s, o) => s + orderDisplayTotal(o), 0);
    if (dailyRevenue === 0) {
      dailyRevenue = orders.filter((o) => isPaidForRevenue(o)).reduce((s, o) => s + orderDisplayTotal(o), 0);
    }

    const statsRow = [
      { label: t("backoffice.ordersToday"), value: String(ordersToday.length), icon: Package, color: "text-primary" },
      {
        label: t("backoffice.pending"),
        value: String(pending.length),
        icon: Clock,
        color: "text-warning",
      },
      {
        label: t("backoffice.completed"),
        value: String(completed.length),
        icon: CheckCircle,
        color: "text-success",
      },
      {
        label: t("backoffice.dailyRevenue"),
        value: `${dailyRevenue.toFixed(0)}€`,
        icon: TrendingUp,
        color: "text-accent",
      },
    ];

    const recent = [...orders]
      .sort((a, b) => {
        const ta = a.createdAt ? new Date(a.createdAt).getTime() : 0;
        const tb = b.createdAt ? new Date(b.createdAt).getTime() : 0;
        return tb - ta;
      })
      .slice(0, 50);

    return { stats: statsRow, recentOrders: recent };
  }, [orders, t]);

  const filteredRecentOrders = useMemo(
    () => recentOrders.filter((o) => matchesDashboardFulfillmentFilter(o, activeFilter)),
    [recentOrders, activeFilter]
  );

  const sourceData = filteredRecentOrders;

  useEffect(() => {
    setCurrentPage(1);
  }, [activeFilter, recentOrders.length]);

  const ITEMS_PER_PAGE = 10;
  const totalPages = Math.ceil(sourceData.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(currentPage, totalPages || 1));
  const paginatedData = sourceData.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-2xl font-bold text-foreground">{t("backoffice.dashboardTitle")}</h1>
        <p className="text-sm text-muted-foreground">{t("backoffice.dashboardSub")}</p>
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
        <div className="flex flex-col items-start gap-4 border-b border-border px-6 pb-6 pt-5">
          <h3 className="font-display text-base font-semibold text-foreground">{t("backoffice.recentOrders")}</h3>
          <div className="flex flex-wrap gap-2">
            {ORDER_TABS.map((tab) => (
              <button
                key={tab.value}
                type="button"
                onClick={() => setActiveFilter(tab.value)}
                className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors ${
                  tab.value === activeFilter ? "bg-primary/10 text-primary" : "text-muted-foreground hover:bg-muted"
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>
        </div>
        <div className="overflow-x-auto">
          {isLoading && (
            <div className="px-6 py-8 text-center text-sm text-muted-foreground">…</div>
          )}
          {!isLoading && recentOrders.length === 0 && (
            <div className="px-6 py-8 text-center text-sm text-muted-foreground">{t("orders.noOrders")}</div>
          )}
          {!isLoading && recentOrders.length > 0 && filteredRecentOrders.length === 0 && (
            <div className="px-6 py-8 text-center text-sm text-muted-foreground">
              {t("backoffice.ordersManagement.noMatches")}
            </div>
          )}
          {!isLoading && recentOrders.length > 0 && filteredRecentOrders.length > 0 && (
            <table className="w-full min-w-[880px]">
              <thead>
                <tr className="border-b border-border text-left text-xs font-medium uppercase tracking-wider text-muted-foreground">
                  <th className="px-6 py-3">{t("backoffice.id")}</th>
                  <th className="px-6 py-3">{t("backoffice.client")}</th>
                  <th className="px-6 py-3">{t("backoffice.services")}</th>
                  <th className="px-6 py-3">{t("backoffice.total")}</th>
                  <th className="px-6 py-3">{t("backoffice.status")}</th>
                  <th className="px-6 py-3">{t("backoffice.ordersManagement.payment")}</th>
                  <th className="px-6 py-3">{t("backoffice.date")}</th>
                  <th className="px-6 py-3 text-right">{t("backoffice.actions")}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {paginatedData.map((order) => (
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
                      <OrderFulfillmentBadge status={order.status} t={t} />
                    </td>
                    <td className="px-6 py-4">{orderPaymentStatusCell(order, t)}</td>
                    <td className="whitespace-nowrap px-6 py-4 text-sm text-muted-foreground">
                      {formatOrderBackofficeDateTime(order.createdAt ?? null, dateLocale)}
                    </td>
                    <td className="px-6 py-4 text-right">
                      <Button variant="outline" size="sm" className="gap-1.5" asChild>
                        <Link to={`/backoffice/orders/${order.id}`}>
                          <Eye className="h-4 w-4" />
                          {t("backoffice.view")}
                        </Link>
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          {!isLoading && recentOrders.length > 0 && filteredRecentOrders.length > 0 && totalPages > 1 ? (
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
