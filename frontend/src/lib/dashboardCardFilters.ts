import type { OrderDto } from "@/types";
import { isDeliveredInMonth, isDeliveredOnDay, isSameLocalCalendarDay } from "@/utils/orderMetrics";
import { needsStaffAction, normalizeOrderStatus } from "@/utils/orderStatus";

/**
 * Prédicat d'une carte cliquable du back-office. `today` est passé explicitement pour que le
 * compteur affiché sur la carte et la liste filtrée soient évalués contre la même date.
 */
export interface DashboardCardFilter {
  /** Clé i18n du libellé — partagée par la carte et la puce du filtre actif. */
  labelKey: string;
  predicate: (order: OrderDto, today: Date) => boolean;
}

/**
 * Prédicats repris À L'IDENTIQUE des cartes du tableau de bord admin. La valeur de la carte est
 * `orders.filter(predicate).length` et la liste affichée est `orders.filter(predicate)` : le
 * nombre affiché et le nombre de lignes listées sont égaux par construction.
 *
 * Le revenu du jour n'a pas d'entrée ici : c'est une somme en euros, pas un ensemble de commandes.
 */
export const ADMIN_CARD_FILTERS: Record<string, DashboardCardFilter> = {
  "orders-today": {
    labelKey: "backoffice.ordersToday",
    predicate: (o, today) => isSameLocalCalendarDay(o.createdAt, today),
  },
  pending: {
    labelKey: "backoffice.pending",
    predicate: (o) => ["PENDING", "RECEIVED"].includes(normalizeOrderStatus(o.status)),
  },
  completed: {
    labelKey: "backoffice.completed",
    // Fenêtre mensuelle ajoutée : sans elle, la carte cumulait TOUTES les livraisons depuis
    // toujours sous un libellé qui laisse entendre le contraire.
    predicate: (o, today) => isDeliveredInMonth(o, today),
  },
};

/**
 * Prédicats repris À L'IDENTIQUE des cartes du tableau de bord employé.
 *
 * Attention : `to-process` et `deliveries-today` ne portent aucune restriction de date malgré
 * leur libellé « aujourd'hui ». Ce comportement est celui d'origine et n'est pas modifié ici —
 * le lien cible le prédicat, pas le libellé.
 */
export const EMPLOYEE_CARD_FILTERS: Record<string, DashboardCardFilter> = {
  "to-process": {
    labelKey: "backoffice.employee.toProcessToday",
    predicate: (o) => needsStaffAction(o.status),
  },
  "pickups-today": {
    labelKey: "backoffice.employee.pickupsToday",
    predicate: (o, today) =>
      isSameLocalCalendarDay(o.createdAt, today) && normalizeOrderStatus(o.status) !== "CANCELLED",
  },
  "deliveries-today": {
    labelKey: "backoffice.employee.deliveriesToday",
    // READY retiré (prêt n'est pas livré) et fenêtre du JOUR appliquée à la transition réelle vers
    // DELIVERED : la carte compte désormais les livraisons effectuées aujourd'hui.
    predicate: (o, today) => isDeliveredOnDay(o, today),
  },
  "ready-in-store": {
    labelKey: "backoffice.employee.readyInStore",
    predicate: (o) => normalizeOrderStatus(o.status) === "READY",
  },
};

/** Clé `?card=` valide pour ce tableau de bord, sinon null (aucun filtre). */
export function parseDashboardCardFilter(
  raw: string | null,
  filters: Record<string, DashboardCardFilter>,
): string | null {
  return raw != null && Object.prototype.hasOwnProperty.call(filters, raw) ? raw : null;
}

/** Commandes correspondant à la carte, les plus récentes d'abord. */
export function ordersForCardFilter(
  orders: OrderDto[],
  filter: DashboardCardFilter,
  today: Date,
): OrderDto[] {
  return orders
    .filter((o) => filter.predicate(o, today))
    .sort((a, b) => {
      const ta = a.createdAt ? new Date(a.createdAt).getTime() : 0;
      const tb = b.createdAt ? new Date(b.createdAt).getTime() : 0;
      return tb - ta;
    });
}
