import type { OrderDto } from "@/types";

/**
 * Date à laquelle la commande est réellement passée à DELIVERED, d'après le journal de statuts.
 *
 * <p>C'est la SEULE source correcte pour « livré » : `createdAt` date la création de la commande, et
 * le statut courant ne dit pas QUAND la transition a eu lieu (une commande livrée le mois dernier
 * porte toujours le statut DELIVERED aujourd'hui). On retient la transition la PLUS RÉCENTE vers
 * DELIVERED, pour qu'une commande re-livrée après un retour compte à sa dernière livraison.
 *
 * <p>Renvoie null si le journal est absent ou ne contient aucune transition vers DELIVERED — la
 * commande n'est alors comptée dans aucune fenêtre, ce qui est le comportement voulu.
 */
export function deliveredAtFromHistory(order: OrderDto): string | null {
  const entries = order.statusHistory ?? [];
  let latest: string | null = null;
  for (const h of entries) {
    if (String(h?.newStatus ?? "").toUpperCase() !== "DELIVERED") continue;
    const at = h?.changedAt ?? null;
    if (!at) continue;
    if (latest == null || at > latest) latest = at;
  }
  return latest;
}

/** Livrée pendant le mois calendaire de `ref` (transition réelle, pas date de création). */
export function isDeliveredInMonth(order: OrderDto, ref: Date = new Date()): boolean {
  return isInSameLocalMonth(deliveredAtFromHistory(order), ref);
}

/** Livrée le jour calendaire de `ref` (transition réelle, pas date de création). */
export function isDeliveredOnDay(order: OrderDto, ref: Date = new Date()): boolean {
  return isSameLocalCalendarDay(deliveredAtFromHistory(order), ref);
}

/** Compare calendar day using `YYYY-MM-DD` prefix when present (avoids TZ drift on naive LocalDateTime strings). */
export function isSameLocalCalendarDay(iso: string | null, ref: Date = new Date()): boolean {
  if (!iso) return false;
  const datePart = iso.slice(0, 10);
  if (/^\d{4}-\d{2}-\d{2}$/.test(datePart)) {
    const y = ref.getFullYear();
    const m = String(ref.getMonth() + 1).padStart(2, "0");
    const day = String(ref.getDate()).padStart(2, "0");
    return datePart === `${y}-${m}-${day}`;
  }
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return false;
  return (
    d.getFullYear() === ref.getFullYear() &&
    d.getMonth() === ref.getMonth() &&
    d.getDate() === ref.getDate()
  );
}

export function isInSameLocalMonth(iso: string | null, ref: Date = new Date()): boolean {
  if (!iso) return false;
  const monthPart = iso.slice(0, 7);
  if (/^\d{4}-\d{2}$/.test(monthPart)) {
    const y = ref.getFullYear();
    const m = String(ref.getMonth() + 1).padStart(2, "0");
    return monthPart === `${y}-${m}`;
  }
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return false;
  return d.getFullYear() === ref.getFullYear() && d.getMonth() === ref.getMonth();
}
