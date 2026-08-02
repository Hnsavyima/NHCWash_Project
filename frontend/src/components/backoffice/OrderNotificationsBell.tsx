import { useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { Bell, CheckCheck } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useQueryClient } from "@tanstack/react-query";
import { Popover, PopoverContent, PopoverTrigger } from "@/components/ui/popover";
import {
  formatOrderBackofficeDateTime,
  OrderFulfillmentBadge,
} from "@/components/backoffice/OrderBackofficeDisplay";
import {
  STAFF_NOTIFICATIONS_QUERY_KEY,
  useStaffNotifications,
} from "@/hooks/useStaffNotifications";
import { useStaffOrders } from "@/hooks/useStaffOrders";
import {
  markAllStaffNotificationsRead,
  markStaffNotificationRead,
} from "@/services/staffNotifications";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";
import { notificationBadgeLabel, recentActiveOrders } from "@/lib/orderNotifications";
import type { StaffNotificationDto } from "@/types";

/**
 * Cloche de notification de l'en-tête back-office (ADMIN / EMPLOYEE).
 *
 * La pastille compte les notifications NON LUES de l'utilisateur connecté — un état propre à chacun,
 * conservé en base : il survit au rechargement, au changement d'appareil et à la reconnexion. Deux
 * membres du personnel voient donc deux compteurs indépendants pour la même commande.
 *
 * Le panneau a deux sections :
 *
 * 1. **Notifications** — la liste par utilisateur : non lues distinguées, clic = marquer lu + naviguer,
 *    action « tout marquer comme lu ». C'est la SEULE source de la pastille.
 * 2. **Dernières commandes** — les 5 commandes actives les plus récentes, annulées exclues. Section
 *    purement informative : pas d'état de lecture, aucune contribution au compteur. Elle existe parce
 *    que les notifications ne couvrent que les commandes postérieures à la mise en service ; elles ne
 *    peuvent donc pas répondre à « les 5 dernières commandes ».
 *
 * Deux sondages de 30 s coexistent, chacun avec sa propre clé de requête : les notifications (charge
 * utile minuscule) et les commandes du personnel. Ce second sondage réutilise la clé
 * `["staff-orders", lang]` des tableaux de bord, si bien que React Query sert la cloche et les tableaux
 * de bord depuis UNE entrée de cache, une requête et un minuteur — monter la cloche sur ces pages
 * n'ajoute donc aucun appel et ne change aucun de leurs compteurs.
 *
 * Limite d'échelle connue : `/employee/orders` renvoie TOUTES les commandes (pas de pagination
 * serveur), et la cloche le sonde désormais sur chaque page du back-office, pas seulement sur les
 * tableaux de bord.
 */
export default function OrderNotificationsBell() {
  const { t, i18n } = useTranslation();
  const [open, setOpen] = useState(false);
  const queryClient = useQueryClient();
  const { data, isLoading, isError } = useStaffNotifications();
  // Même clé que les tableaux de bord : une seule requête, un seul minuteur, mêmes données.
  const { data: staffOrders = [] } = useStaffOrders();
  const dateLocale = dateLocaleFromI18n(i18n.language);

  const items = data?.items ?? [];
  const unreadCount = data?.unreadCount ?? 0;
  const recentOrders = useMemo(() => recentActiveOrders(staffOrders), [staffOrders]);

  const refresh = () => queryClient.invalidateQueries({ queryKey: STAFF_NOTIFICATIONS_QUERY_KEY });

  /**
   * Le clic navigue via le <Link> ; le marquage part en parallèle. Un échec réseau ne doit pas retenir
   * la navigation — la notification restera simplement non lue et le prochain sondage la remontera.
   */
  const handleOpenEntry = (notification: StaffNotificationDto) => {
    setOpen(false);
    if (notification.readAt) return;
    void markStaffNotificationRead(notification.id).then(refresh).catch(() => undefined);
  };

  const handleMarkAllRead = () => {
    void markAllStaffNotificationsRead().then(refresh).catch(() => undefined);
  };

  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger asChild>
        <button
          type="button"
          className="relative inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-muted hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          aria-label={t("backoffice.notifications.open")}
          title={t("backoffice.notifications.open")}
        >
          <Bell className="h-4 w-4" aria-hidden />
          {/* Pastille masquée en totalité à zéro : pas de « 0 » affiché. */}
          {unreadCount > 0 ? (
            <span
              aria-hidden
              className="pointer-events-none absolute -right-1 -top-1 inline-flex min-w-[1.15rem] items-center justify-center rounded-full bg-destructive px-1 text-[0.65rem] font-bold leading-[1.15rem] text-destructive-foreground"
            >
              {notificationBadgeLabel(unreadCount)}
            </span>
          ) : null}
          {/* La pastille est décorative ; le compte est donné en toutes lettres aux lecteurs d'écran. */}
          <span className="sr-only">{t("backoffice.notifications.unread", { count: unreadCount })}</span>
        </button>
      </PopoverTrigger>

      <PopoverContent
        align="end"
        collisionPadding={8}
        className="w-[min(22rem,calc(100vw-2rem))] max-h-[70vh] overflow-y-auto p-0"
      >
        {/* --- Section 1 : notifications (seule source de la pastille) --- */}
        <div className="flex items-start justify-between gap-2 border-b border-border px-4 py-3">
          <div className="min-w-0">
            <p id="bell-section-notifications" className="font-display text-sm font-semibold text-foreground">
              {t("backoffice.notifications.sectionNotifications")}
            </p>
            <p className="text-xs text-muted-foreground">
              {t("backoffice.notifications.unread", { count: unreadCount })}
            </p>
          </div>
          {unreadCount > 0 ? (
            <button
              type="button"
              onClick={handleMarkAllRead}
              className="inline-flex shrink-0 items-center gap-1 rounded-md px-2 py-1 text-xs font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
            >
              <CheckCheck className="h-3.5 w-3.5" aria-hidden />
              {t("backoffice.notifications.markAllRead")}
            </button>
          ) : null}
        </div>

        {isLoading ? (
          <p className="px-4 py-6 text-center text-sm text-muted-foreground">
            {t("backoffice.notifications.loading")}
          </p>
        ) : isError ? (
          <p className="px-4 py-6 text-center text-sm text-muted-foreground">
            {t("backoffice.notifications.error")}
          </p>
        ) : items.length === 0 ? (
          <p className="px-4 py-6 text-center text-sm text-muted-foreground">
            {t("backoffice.notifications.empty")}
          </p>
        ) : (
          <ul className="divide-y divide-border" aria-labelledby="bell-section-notifications">
            {items.map((notification) => {
              const unread = notification.readAt == null;
              return (
                <li key={notification.id}>
                  <Link
                    to={`/backoffice/orders/${notification.orderId}`}
                    onClick={() => handleOpenEntry(notification)}
                    // Non lue : fond teinté + point. Lue : sobre et atténuée. La distinction ne repose
                    // pas sur la seule couleur — le point et l'opacité la portent aussi.
                    className={`block px-4 py-3 transition-colors hover:bg-muted/50 focus-visible:outline-none focus-visible:bg-muted/50 focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring ${
                      unread ? "bg-primary/5" : "opacity-70"
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2">
                      <span className="flex min-w-0 items-center gap-1.5 text-sm font-medium text-foreground">
                        {unread ? (
                          <span
                            aria-hidden
                            className="inline-block h-1.5 w-1.5 shrink-0 rounded-full bg-primary"
                          />
                        ) : null}
                        <span className="truncate">{notification.orderReference}</span>
                      </span>
                      {notification.orderStatus ? (
                        <OrderFulfillmentBadge status={notification.orderStatus} t={t} />
                      ) : null}
                    </div>
                    <p className="mt-1 truncate text-sm text-muted-foreground">
                      {notification.clientName ?? "—"}
                    </p>
                    <div className="mt-1 flex flex-wrap items-baseline justify-between gap-x-2 gap-y-0.5">
                      <span className="text-sm font-medium text-foreground">
                        {notification.totalAmount != null
                          ? `${notification.totalAmount.toFixed(2)}€`
                          : "—"}
                      </span>
                      <span className="text-xs text-muted-foreground">
                        {formatOrderBackofficeDateTime(notification.createdAt, dateLocale)}
                      </span>
                    </div>
                    <span className="sr-only">
                      {unread
                        ? t("backoffice.notifications.stateUnread")
                        : t("backoffice.notifications.stateRead")}
                    </span>
                  </Link>
                </li>
              );
            })}
          </ul>
        )}

        {/* --- Section 2 : historique informatif. Aucun état de lecture, aucun effet sur la pastille. --- */}
        <div className="border-y border-border bg-muted/30 px-4 py-2">
          <p id="bell-section-orders" className="font-display text-xs font-semibold uppercase tracking-wider text-muted-foreground">
            {t("backoffice.notifications.sectionRecentOrders")}
          </p>
        </div>

        {recentOrders.length === 0 ? (
          <p className="px-4 py-4 text-center text-sm text-muted-foreground">
            {t("backoffice.notifications.ordersEmpty")}
          </p>
        ) : (
          <ul className="divide-y divide-border" aria-labelledby="bell-section-orders">
            {recentOrders.map((order) => (
              <li key={order.id}>
                <Link
                  to={`/backoffice/orders/${order.id}`}
                  onClick={() => setOpen(false)}
                  className="flex items-center justify-between gap-2 px-4 py-2.5 transition-colors hover:bg-muted/50 focus-visible:outline-none focus-visible:bg-muted/50 focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring"
                >
                  <span className="flex min-w-0 flex-col">
                    <span className="truncate text-sm font-medium text-foreground">
                      CMD-{String(order.id).padStart(3, "0")}
                    </span>
                    <span className="text-xs text-muted-foreground">
                      {formatOrderBackofficeDateTime(order.createdAt ?? null, dateLocale)}
                    </span>
                  </span>
                  <OrderFulfillmentBadge status={order.status} t={t} />
                </Link>
              </li>
            ))}
          </ul>
        )}
      </PopoverContent>
    </Popover>
  );
}
