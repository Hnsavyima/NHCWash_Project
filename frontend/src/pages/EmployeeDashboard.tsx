import { useEffect, useMemo, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { ClipboardList, Eye, Truck, PackageCheck, Store, X } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Button } from "@/components/ui/button";
import { useStaffOrders } from "@/hooks/useStaffOrders";
import { ORDER_STATUS_CONFIG, orderClientDisplayName, orderDisplayTotal, orderServiceSummary } from "@/types";
import { isPriorityQueueOrder } from "@/utils/orderStatus";
import { ApiError } from "@/lib/api";
import { Pagination } from "@/components/ui/pagination";
import {
  EMPLOYEE_CARD_FILTERS,
  ordersForCardFilter,
  parseDashboardCardFilter,
} from "@/lib/dashboardCardFilters";

export default function EmployeeDashboard() {
  const { t } = useTranslation();
  const { data: orders = [], isLoading, error } = useStaffOrders();
  const [currentPage, setCurrentPage] = useState(1);

  // Même convention que le tableau de bord client : l'URL porte le filtre actif.
  const [searchParams, setSearchParams] = useSearchParams();
  const cardFilterKey = parseDashboardCardFilter(searchParams.get("card"), EMPLOYEE_CARD_FILTERS);
  const cardFilter = cardFilterKey ? EMPLOYEE_CARD_FILTERS[cardFilterKey] : null;

  const clearCardFilter = () => {
    const next = new URLSearchParams(searchParams);
    next.delete("card");
    setSearchParams(next, { replace: true });
  };

  const { stats, priorityOrders, cardFilteredOrders } = useMemo(() => {
    const today = new Date();

    // Le compteur de chaque carte est calculé avec le prédicat qui filtrera la liste.
    const countFor = (key: string) =>
      orders.filter((o) => EMPLOYEE_CARD_FILTERS[key].predicate(o, today)).length;

    const statsRow = [
      {
        cardKey: "to-process",
        label: t(EMPLOYEE_CARD_FILTERS["to-process"].labelKey),
        value: String(countFor("to-process")),
        icon: ClipboardList,
        color: "text-warning",
      },
      {
        cardKey: "pickups-today",
        label: t(EMPLOYEE_CARD_FILTERS["pickups-today"].labelKey),
        value: String(countFor("pickups-today")),
        icon: Truck,
        color: "text-primary",
      },
      {
        cardKey: "deliveries-today",
        label: t(EMPLOYEE_CARD_FILTERS["deliveries-today"].labelKey),
        value: String(countFor("deliveries-today")),
        icon: PackageCheck,
        color: "text-info",
      },
      {
        cardKey: "ready-in-store",
        label: t(EMPLOYEE_CARD_FILTERS["ready-in-store"].labelKey),
        value: String(countFor("ready-in-store")),
        icon: Store,
        color: "text-success",
      },
    ];

    const priority = orders.filter((o) => isPriorityQueueOrder(o.status));

    return {
      stats: statsRow,
      priorityOrders: priority,
      // La file prioritaire exclut DELIVERED et CANCELLED : les cartes qui les comptent ne
      // pourraient jamais y être reproduites. Le filtre s'applique donc au tableau COMPLET.
      cardFilteredOrders: cardFilter ? ordersForCardFilter(orders, cardFilter, today) : [],
    };
  }, [orders, t, cardFilter]);

  const sourceData = cardFilter ? cardFilteredOrders : priorityOrders;

  useEffect(() => {
    setCurrentPage(1);
  }, [priorityOrders.length, cardFilterKey]);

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
        {stats.map((stat) => {
          const isActive = stat.cardKey === cardFilterKey;
          // Recliquer la carte active pointe vers /backoffice sans paramètre : le filtre est retiré.
          return (
            <Link
              key={stat.label}
              to={isActive ? "/backoffice" : `/backoffice?card=${stat.cardKey}`}
              aria-pressed={isActive}
              className={`block rounded-xl border border-border bg-card p-5 shadow-card transition-colors hover:bg-muted/50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 ${
                isActive ? "border-primary/50 ring-2 ring-primary/30" : ""
              }`}
            >
              <div className="flex items-center justify-between">
                <span className="text-sm text-muted-foreground">{stat.label}</span>
                <stat.icon className={`h-5 w-5 ${stat.color}`} />
              </div>
              <p className="mt-2 font-display text-2xl font-bold text-foreground">
                {isLoading ? "…" : stat.value}
              </p>
            </Link>
          );
        })}
      </div>

      <div className="rounded-xl border border-border bg-card shadow-card">
        <div className="flex items-center justify-between border-b border-border px-6 py-4">
          {cardFilter ? (
            // Le titre « Commandes prioritaires » ne décrirait plus la liste (elle peut contenir
            // des commandes livrées) : la puce du filtre le remplace.
            <span className="inline-flex items-center gap-2 rounded-full border border-primary/30 bg-primary/5 py-1 pl-3 pr-1 text-sm font-medium text-primary">
              {t(cardFilter.labelKey)} · {sourceData.length}
              <button
                type="button"
                onClick={clearCardFilter}
                aria-label={t("backoffice.dashboardFilter.clear")}
                title={t("backoffice.dashboardFilter.clear")}
                className="rounded-full p-1 transition-colors hover:bg-primary/10 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            </span>
          ) : (
            <h3 className="font-display text-base font-semibold text-foreground">{t("backoffice.employee.priorityOrders")}</h3>
          )}
        </div>
        <div className="overflow-x-auto">
          {isLoading && (
            <div className="px-6 py-8 text-center text-sm text-muted-foreground">…</div>
          )}
          {!isLoading && sourceData.length === 0 && (
            <div className="px-6 py-8 text-center text-sm text-muted-foreground">
              {cardFilter ? t("backoffice.ordersManagement.noMatches") : t("backoffice.employee.noPriority")}
            </div>
          )}
          {!isLoading && sourceData.length > 0 && (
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
                      <td
                        className="max-w-[220px] truncate px-6 py-4 text-sm text-muted-foreground"
                        title={orderServiceSummary(order)}
                      >
                        {orderServiceSummary(order)}
                      </td>
                      <td className="px-6 py-4 text-sm font-medium text-foreground">
                        {orderDisplayTotal(order).toFixed(2)}€
                      </td>
                      <td className="px-6 py-4">
                        <span className={`inline-flex items-center whitespace-nowrap rounded-full px-3 py-1 text-xs font-medium ${statusCfg.color}`}>
                          {t(`status.${order.status}`, { defaultValue: order.status })}
                        </span>
                      </td>
                      {/* Ce contrôle était un <button> sans handler : il ne naviguait nulle part. Même
                          motif que AdminDashboard et OrdersManagement — l'employé est autorisé sur
                          /backoffice/orders/:id (ProtectedRoute ADMIN+EMPLOYEE) et sur
                          GET /api/employee/orders/{id}. */}
                      <td className="px-6 py-4">
                        <Button variant="outline" size="sm" className="gap-1.5" asChild>
                          <Link to={`/backoffice/orders/${order.id}`}>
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
          )}
          {!isLoading && sourceData.length > 0 && totalPages > 1 ? (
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
