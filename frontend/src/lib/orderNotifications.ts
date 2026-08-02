import type { OrderDto } from "@/types";
import { normalizeOrderStatus } from "@/utils/orderStatus";

/** Au-delà, le badge affiche « 99+ » : la pastille doit rester lisible dans l'en-tête. */
export const NOTIFICATION_BADGE_MAX = 99;

/** Nombre de commandes listées dans la section « Dernières commandes » de la cloche. */
export const RECENT_ORDERS_LIMIT = 5;

/** Texte de la pastille ; au-delà du plafond, « 99+ » plutôt qu'un nombre qui déborde. */
export function notificationBadgeLabel(count: number): string {
  return count > NOTIFICATION_BADGE_MAX ? `${NOTIFICATION_BADGE_MAX}+` : String(count);
}

/**
 * Les `limit` commandes actives les plus récentes, pour la section historique de la cloche.
 *
 * <p>Les commandes annulées sont exclues : cette section montre le travail en cours, pas l'archive.
 * La notification correspondante, elle, subsiste dans la première section — elle enregistre un
 * événement passé, indépendant du statut courant de la commande.
 *
 * <p>Section purement informative : aucun état de lecture, aucune contribution au compteur de la
 * pastille.
 *
 * <p>`createdAt` absent ⇒ trié en dernier plutôt qu'écarté : une commande sans date reste visible.
 */
export function recentActiveOrders(
  orders: readonly OrderDto[],
  limit: number = RECENT_ORDERS_LIMIT,
): OrderDto[] {
  return orders
    .filter((o) => normalizeOrderStatus(o.status) !== "CANCELLED")
    .slice()
    .sort((a, b) => {
      const ta = a.createdAt ? new Date(a.createdAt).getTime() : 0;
      const tb = b.createdAt ? new Date(b.createdAt).getTime() : 0;
      return tb - ta;
    })
    .slice(0, limit);
}
