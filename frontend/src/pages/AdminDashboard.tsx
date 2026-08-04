import { useEffect, useMemo, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { Package, Clock, CheckCircle, TrendingUp, Eye, X } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useStaffOrders } from "@/hooks/useStaffOrders";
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
import {
  ADMIN_CARD_FILTERS,
  ordersForCardFilter,
  parseDashboardCardFilter,
} from "@/lib/dashboardCardFilters";

/** Dashboard tabs: `value` must match backend {@link OrderDto#status}; `key` is the i18n label key. */
const ORDER_TABS = [
  { key: "backoffice.filterAll", value: "ALL" },
  { key: "status.PENDING", value: "PENDING" },
  { key: "status.RECEIVED", value: "RECEIVED" },
  { key: "status.PROCESSING", value: "PROCESSING" },
  { key: "status.READY", value: "READY" },
  { key: "status.DELIVERED", value: "DELIVERED" },
  { key: "status.CANCELLED", value: "CANCELLED" },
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

  // L'URL est l'unique source de vérité du filtre de carte : le retour arrière du navigateur
  // reste cohérent avec la puce affichée. Les clés inconnues retombent sur « aucun filtre ».
  const [searchParams, setSearchParams] = useSearchParams();
  const cardFilterKey = parseDashboardCardFilter(searchParams.get("card"), ADMIN_CARD_FILTERS);
  const cardFilter = cardFilterKey ? ADMIN_CARD_FILTERS[cardFilterKey] : null;

  const clearCardFilter = () => {
    const next = new URLSearchParams(searchParams);
    next.delete("card");
    setSearchParams(next, { replace: true });
  };

  const { stats, recentOrders, cardFilteredOrders } = useMemo(() => {
    const today = new Date();
    const ordersToday = orders.filter((o) => isSameLocalCalendarDay(o.createdAt, today));
    const paidToday = ordersToday.filter((o) => isPaidForRevenue(o));
    let dailyRevenue = paidToday.reduce((s, o) => s + orderDisplayTotal(o), 0);
    if (dailyRevenue === 0) {
      dailyRevenue = orders.filter((o) => isPaidForRevenue(o)).reduce((s, o) => s + orderDisplayTotal(o), 0);
    }

    // Le compteur de chaque carte cliquable est calculé avec le prédicat qui filtrera la liste :
    // une seule expression, utilisée deux fois.
    const countFor = (key: string) =>
      orders.filter((o) => ADMIN_CARD_FILTERS[key].predicate(o, today)).length;

    const statsRow = [
      {
        cardKey: "orders-today",
        label: t(ADMIN_CARD_FILTERS["orders-today"].labelKey),
        value: String(countFor("orders-today")),
        icon: Package,
        color: "text-primary",
      },
      {
        cardKey: "pending",
        label: t(ADMIN_CARD_FILTERS.pending.labelKey),
        value: String(countFor("pending")),
        icon: Clock,
        color: "text-warning",
      },
      {
        cardKey: "completed",
        label: t(ADMIN_CARD_FILTERS.completed.labelKey),
        value: String(countFor("completed")),
        icon: CheckCircle,
        color: "text-success",
      },
      {
        // Somme en euros : aucune liste ne peut « contenir » ce nombre, la carte reste inerte.
        cardKey: null,
        label: t("backoffice.dailyRevenue"),
        value: `${dailyRevenue.toFixed(0)}€`,
        icon: TrendingUp,
        color: "text-accent",
      },
    ];

    const sorted = [...orders].sort((a, b) => {
      const ta = a.createdAt ? new Date(a.createdAt).getTime() : 0;
      const tb = b.createdAt ? new Date(b.createdAt).getTime() : 0;
      return tb - ta;
    });

    return {
      stats: statsRow,
      recentOrders: sorted.slice(0, 50),
      // Filtre de carte : appliqué au tableau COMPLET (celui que la carte a compté), sans la
      // troncature à 50 — sinon une carte à 60 n'afficherait que 50 lignes.
      cardFilteredOrders: cardFilter ? ordersForCardFilter(orders, cardFilter, today) : [],
    };
  }, [orders, t, cardFilter]);

  const filteredRecentOrders = useMemo(
    () => recentOrders.filter((o) => matchesDashboardFulfillmentFilter(o, activeFilter)),
    [recentOrders, activeFilter]
  );

  const sourceData = cardFilter ? cardFilteredOrders : filteredRecentOrders;

  // Filtre de carte et onglets de statut s'excluent : les composer en ET casserait l'égalité
  // entre le nombre affiché sur la carte et le nombre de lignes listées.
  useEffect(() => {
    if (cardFilterKey) setActiveFilter("ALL");
  }, [cardFilterKey]);

  const selectStatusTab = (value: (typeof ORDER_TABS)[number]["value"]) => {
    setActiveFilter(value);
    if (cardFilterKey) clearCardFilter();
  };

  useEffect(() => {
    setCurrentPage(1);
  }, [activeFilter, cardFilterKey, recentOrders.length]);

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
        {stats.map((stat) => {
          const cardClass = "rounded-xl border border-border bg-card p-5 shadow-card";
          const content = (
            <>
              <div className="flex items-center justify-between">
                <span className="text-sm text-muted-foreground">{stat.label}</span>
                <stat.icon className={`h-5 w-5 ${stat.color}`} />
              </div>
              <p className="mt-2 font-display text-2xl font-bold text-foreground">
                {isLoading ? "…" : stat.value}
              </p>
            </>
          );
          // Un <Link> donne nativement le focus clavier et l'activation par Entrée. Recliquer la
          // carte active pointe vers /backoffice sans paramètre : le filtre est retiré.
          if (!stat.cardKey) {
            return (
              <div key={stat.label} className={cardClass}>
                {content}
              </div>
            );
          }
          const isActive = stat.cardKey === cardFilterKey;
          return (
            <Link
              key={stat.label}
              to={isActive ? "/backoffice" : `/backoffice?card=${stat.cardKey}`}
              aria-pressed={isActive}
              className={`${cardClass} block transition-colors hover:bg-muted/50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 ${
                isActive ? "border-primary/50 ring-2 ring-primary/30" : ""
              }`}
            >
              {content}
            </Link>
          );
        })}
      </div>

      <div className="rounded-xl border border-border bg-card shadow-card">
        <div className="flex flex-col items-start gap-4 border-b border-border px-6 pb-6 pt-5">
          {cardFilter ? (
            // Le titre « Commandes récentes » ne décrirait plus la liste (jeu complet, non tronqué) :
            // la puce du filtre le remplace et porte le total + le retrait en un clic.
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
            <h3 className="font-display text-base font-semibold text-foreground">{t("backoffice.recentOrders")}</h3>
          )}
          <div className="flex flex-wrap gap-2">
            {ORDER_TABS.map((tab) => (
              <button
                key={tab.value}
                type="button"
                onClick={() => selectStatusTab(tab.value)}
                className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors ${
                  tab.value === activeFilter ? "bg-primary/10 text-primary" : "text-muted-foreground hover:bg-muted"
                }`}
              >
                {t(tab.key)}
              </button>
            ))}
          </div>
        </div>
        <div className="overflow-x-auto">
          {isLoading && (
            <div className="px-6 py-8 text-center text-sm text-muted-foreground">…</div>
          )}
          {!isLoading && orders.length === 0 && (
            <div className="px-6 py-8 text-center text-sm text-muted-foreground">{t("orders.noOrders")}</div>
          )}
          {!isLoading && orders.length > 0 && sourceData.length === 0 && (
            <div className="px-6 py-8 text-center text-sm text-muted-foreground">
              {t("backoffice.ordersManagement.noMatches")}
            </div>
          )}
          {!isLoading && orders.length > 0 && sourceData.length > 0 && (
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
          {!isLoading && orders.length > 0 && sourceData.length > 0 && totalPages > 1 ? (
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
