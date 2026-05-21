import { useMemo } from "react";
import { Link } from "react-router-dom";
import { PlusCircle, Package, Clock, CheckCircle, ArrowRight, TrendingUp } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useTranslation } from "react-i18next";
import ClientLayout from "@/components/layouts/ClientLayout";
import { useQuery } from "@tanstack/react-query";
import { getOrders } from "@/services/orders";
import { tCatalog } from "@/i18n/catalog";
import { orderDisplayTotal, orderServiceSummary, statusBadgeClass } from "@/types";
import { isInSameLocalMonth } from "@/utils/orderMetrics";
import {
  countsTowardTotalSpent,
  isOrderActiveClient,
  isOrderPendingClient,
  normalizeOrderStatus,
} from "@/utils/orderStatus";
import { useAuth } from "@/auth/AuthContext";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";

const ClientDashboard = () => {
  const { t, i18n } = useTranslation();
  const { user } = useAuth();
  const { data: orders = [], isLoading, error } = useQuery({
    queryKey: ["orders"],
    queryFn: getOrders,
    refetchOnWindowFocus: true,
  });

  const { activeCount, pendingCount, deliveredMonthCount, totalSpent } = useMemo(() => {
    const activeCount = orders.filter((o) => isOrderActiveClient(o.status)).length;
    const pendingCount = orders.filter((o) => isOrderPendingClient(o.status)).length;
    const deliveredMonthCount = orders.filter((o) => {
      const s = normalizeOrderStatus(o.status);
      return (s === "DELIVERED" || s === "PAID") && isInSameLocalMonth(o.createdAt);
    }).length;
    const totalSpent = orders
      .filter((o) => countsTowardTotalSpent(o))
      .reduce((sum, o) => sum + orderDisplayTotal(o), 0);
    return { activeCount, pendingCount, deliveredMonthCount, totalSpent };
  }, [orders]);

  const stats = [
    { label: t("dashboard.activeOrders"), value: String(activeCount), icon: Package, color: "text-primary" },
    { label: t("dashboard.pending"), value: String(pendingCount), icon: Clock, color: "text-warning" },
    { label: t("dashboard.deliveredMonth"), value: String(deliveredMonthCount), icon: CheckCircle, color: "text-success" },
    { label: t("dashboard.totalSpent"), value: `${totalSpent.toFixed(0)}€`, icon: TrendingUp, color: "text-primary" },
  ];

  const formatDate = (iso: string | null) =>
    iso
      ? new Date(iso).toLocaleDateString(dateLocaleFromI18n(i18n.language), {
          day: "numeric",
          month: "short",
          year: "numeric",
        })
      : "—";

  const firstName = user?.firstName ?? "";

  return (
    <ClientLayout>
      <div className="space-y-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h1 className="font-display text-2xl font-bold text-foreground">
              {t("dashboard.greeting", { name: firstName })}
            </h1>
            <p className="text-sm text-muted-foreground">{t("dashboard.summary")}</p>
          </div>
          <Link to="/dashboard/new-order">
            <Button className="gap-2 gradient-hero border-0 text-primary-foreground hover:opacity-90">
              <PlusCircle className="h-4 w-4" /> {t("dashboard.newOrder")}
            </Button>
          </Link>
        </div>

        {error && (
          <p className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-sm text-destructive">
            {(error as Error).message}
          </p>
        )}

        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {stats.map((stat) => (
            <div key={stat.label} className="rounded-xl border border-border bg-card p-5 shadow-card">
              <div className="flex items-center justify-between">
                <span className="text-sm text-muted-foreground">{stat.label}</span>
                <stat.icon className={`h-5 w-5 ${stat.color}`} />
              </div>
              <p className="mt-2 font-display text-2xl font-bold text-foreground">{stat.value}</p>
            </div>
          ))}
        </div>

        <div className="rounded-xl border border-border bg-card shadow-card">
          <div className="flex items-center justify-between border-b border-border px-6 py-4">
            <h3 className="font-display text-base font-semibold text-foreground">{t("dashboard.recentOrders")}</h3>
            <Link to="/dashboard/orders" className="flex items-center gap-1 text-sm text-primary hover:underline">
              {t("dashboard.viewAll")} <ArrowRight className="h-3 w-3" />
            </Link>
          </div>
          <div className="divide-y divide-border">
            {isLoading && (
              <div className="px-6 py-8 text-center text-sm text-muted-foreground">…</div>
            )}
            {!isLoading &&
              orders.slice(0, 4).map((order) => {
                const badgeClass = statusBadgeClass(order.status);
                return (
                  <Link
                    key={order.id}
                    to={`/dashboard/orders/${order.id}`}
                    className="flex items-center justify-between px-6 py-4 transition-colors hover:bg-muted/50"
                  >
                    <div className="flex items-center gap-4">
                      <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-primary/5">
                        <Package className="h-5 w-5 text-primary" />
                      </div>
                      <div>
                        <p className="text-sm font-medium text-foreground">CMD-{String(order.id).padStart(3, "0")}</p>
                        <p className="text-xs text-muted-foreground">
                          {orderServiceSummary(order, (name) => tCatalog(t, name))} • {formatDate(order.createdAt)}
                        </p>
                      </div>
                    </div>
                    <div className="flex items-center gap-4">
                      <span className={`rounded-full px-3 py-1 text-xs font-medium ${badgeClass}`}>
                        {t(`status.${order.status}`, { defaultValue: order.status })}
                      </span>
                      <span className="text-sm font-semibold text-foreground">
                        {orderDisplayTotal(order).toFixed(2)}€
                      </span>
                    </div>
                  </Link>
                );
              })}
            {!isLoading && orders.length === 0 && (
              <div className="px-6 py-8 text-center text-sm text-muted-foreground">{t("orders.noOrders")}</div>
            )}
          </div>
        </div>
      </div>
    </ClientLayout>
  );
};

export default ClientDashboard;
