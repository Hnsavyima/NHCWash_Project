import { Link, useSearchParams } from "react-router-dom";
import { Package, Search, X } from "lucide-react";
import { useEffect, useMemo, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { Input } from "@/components/ui/input";
import ClientLayout from "@/components/layouts/ClientLayout";
import { orderDisplayTotal, orderServiceSummary, statusBadgeClass, type OrderDto } from "@/types";
import { getOrders } from "@/services/orders";
import { orderPaymentModeLabel } from "@/lib/orderPaymentMode";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";
import { Pagination } from "@/components/ui/pagination";
import { isDeliveredInMonth } from "@/utils/orderMetrics";
import { isOrderActiveClient, isOrderPendingClient, normalizeOrderStatus } from "@/utils/orderStatus";

/** Row badge: refunds override fulfillment; cancelled next; otherwise fulfillment status. */
function clientOrdersRowBadgeStatus(order: OrderDto): string {
  const ps = (order.paymentStatus ?? "").toUpperCase();
  if (ps === "REFUNDED") return "REFUNDED";
  if (order.status === "CANCELLED") return "CANCELLED";
  return order.status;
}

/** Filtres pilotés par `?filter=` depuis les cartes du tableau de bord client. */
const CLIENT_ORDER_FILTERS = ["active", "pending", "delivered-month"] as const;
type ClientOrderFilter = (typeof CLIENT_ORDER_FILTERS)[number];

function parseClientOrderFilter(raw: string | null): ClientOrderFilter | null {
  return CLIENT_ORDER_FILTERS.includes(raw as ClientOrderFilter) ? (raw as ClientOrderFilter) : null;
}

/**
 * Prédicats repris À L'IDENTIQUE des cartes du tableau de bord (ClientDashboard), et appliqués au
 * même jeu de données (même requête `["orders", lang]`) : le nombre affiché sur la carte et le
 * nombre de commandes listées ici sont donc égaux par construction.
 */
function clientOrderMatchesFilter(order: OrderDto, filter: ClientOrderFilter | null): boolean {
  if (!filter) return true;
  if (filter === "active") return isOrderActiveClient(order.status);
  if (filter === "pending") return isOrderPendingClient(order.status);
  // Repris À L'IDENTIQUE de la carte du tableau de bord (voir ClientDashboard) : même helper
  // partagé, donc le nombre affiché sur la carte et le nombre de lignes listées ici restent égaux
  // par construction.
  return isDeliveredInMonth(order);
}

const FILTER_LABEL_KEYS: Record<ClientOrderFilter, string> = {
  active: "orders.filterActive",
  pending: "orders.filterPending",
  "delivered-month": "orders.filterDeliveredMonth",
};

const OrdersPage = () => {
  const { t, i18n } = useTranslation();
  const lang = (i18n.language || "fr").slice(0, 2);
  const [search, setSearch] = useState("");
  const [currentPage, setCurrentPage] = useState(1);
  // L'URL est l'unique source de vérité du filtre : lu au montage, et le retour arrière du
  // navigateur reste cohérent avec la puce affichée.
  const [searchParams, setSearchParams] = useSearchParams();
  const filter = parseClientOrderFilter(searchParams.get("filter"));

  const clearFilter = () => {
    const next = new URLSearchParams(searchParams);
    next.delete("filter");
    setSearchParams(next, { replace: true });
  };

  const { data: orders = [], isLoading, error } = useQuery({
    queryKey: ["orders", lang],
    queryFn: () => getOrders(lang),
    refetchOnWindowFocus: true,
  });

  const filteredOrders = useMemo(() => {
    return orders.filter((o) => {
      if (!clientOrderMatchesFilter(o, filter)) return false;
      if (!search) return true;
      const cmd = `CMD-${String(o.id).padStart(3, "0")}`;
      return (
        cmd.toLowerCase().includes(search.toLowerCase()) ||
        String(o.id).includes(search)
      );
    });
  }, [orders, search, filter]);

  useEffect(() => {
    setCurrentPage(1);
  }, [search, filter]);

  const ITEMS_PER_PAGE = 10;
  const totalPages = Math.ceil(filteredOrders.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(currentPage, totalPages || 1));
  const paginatedOrders = filteredOrders.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  const formatDate = (iso: string | null) =>
    iso
      ? new Date(iso).toLocaleDateString(dateLocaleFromI18n(i18n.language), {
          day: "numeric",
          month: "short",
          year: "numeric",
        })
      : "—";

  return (
    <ClientLayout>
      <div className="space-y-6">
        <div>
          <h1 className="font-display text-2xl font-bold text-foreground">{t("orders.title")}</h1>
          <p className="text-sm text-muted-foreground">{t("orders.subtitle")}</p>
        </div>

        {error && (
          <p className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-sm text-destructive">
            {(error as Error).message}
          </p>
        )}

        <div className="flex flex-wrap items-center gap-3">
          <div className="relative w-full max-w-sm">
            <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              placeholder={t("orders.searchPlaceholder")}
              className="pl-10"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
          {filter && (
            <span className="inline-flex items-center gap-2 rounded-full border border-primary/30 bg-primary/5 py-1 pl-3 pr-1 text-sm font-medium text-primary">
              {t(FILTER_LABEL_KEYS[filter])} · {filteredOrders.length}
              <button
                type="button"
                onClick={clearFilter}
                aria-label={t("orders.clearFilter")}
                title={t("orders.clearFilter")}
                className="rounded-full p-1 transition-colors hover:bg-primary/10 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            </span>
          )}
        </div>

        {isLoading && <div className="text-sm text-muted-foreground">…</div>}

        {!isLoading && filteredOrders.length === 0 ? (
          <div className="flex flex-col items-center justify-center rounded-xl border border-border bg-card p-12 text-center shadow-card">
            <Package className="h-12 w-12 text-muted-foreground/50" />
            <h3 className="mt-4 font-display text-lg font-semibold text-foreground">{t("orders.noOrders")}</h3>
            <p className="mt-1 text-sm text-muted-foreground">{t("orders.noOrdersSub")}</p>
          </div>
        ) : (
          !isLoading && (
            <div className="overflow-hidden rounded-xl border border-border bg-card shadow-card">
              <div className="divide-y divide-border">
                {paginatedOrders.map((order) => {
                  const rowStatus = clientOrdersRowBadgeStatus(order);
                  const badgeClass = statusBadgeClass(rowStatus);
                  return (
                    <Link
                      key={order.id}
                      to={`/dashboard/orders/${order.id}`}
                      className="flex items-center justify-between gap-4 px-6 py-4 transition-colors hover:bg-muted/50"
                    >
                      <div className="flex min-w-0 items-center gap-4">
                        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-primary/5">
                          <Package className="h-5 w-5 text-primary" />
                        </div>
                        <div className="min-w-0">
                          <p className="text-sm font-medium text-foreground">CMD-{String(order.id).padStart(3, "0")}</p>
                          {/* La liste des services est tronquée, la date ne l'est jamais : une commande à dix
                              services ne doit pas repousser le badge et le montant hors de la ligne. */}
                          <p className="flex min-w-0 items-baseline gap-1 text-xs text-muted-foreground">
                            <span className="min-w-0 truncate">{orderServiceSummary(order)}</span>
                            <span className="shrink-0">• {formatDate(order.createdAt)}</span>
                          </p>
                          <p className="mt-0.5 truncate text-xs text-muted-foreground">{orderPaymentModeLabel(t, order)}</p>
                        </div>
                      </div>
                      <div className="flex shrink-0 items-center justify-end gap-6">
                        <div className="shrink-0">
                          <span className={`inline-flex rounded-full px-3 py-1 text-xs font-medium ${badgeClass}`}>
                            {t(`status.${rowStatus}`, { defaultValue: rowStatus })}
                          </span>
                        </div>
                        <span className="w-24 shrink-0 text-right text-sm font-semibold tabular-nums text-foreground">
                          {orderDisplayTotal(order).toFixed(2)}€
                        </span>
                      </div>
                    </Link>
                  );
                })}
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
          )
        )}
      </div>
    </ClientLayout>
  );
};

export default OrdersPage;
