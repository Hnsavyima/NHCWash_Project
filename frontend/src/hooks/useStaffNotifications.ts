import { useQuery } from "@tanstack/react-query";
import { getStaffNotifications } from "@/services/staffNotifications";

/** Même cadence que l'ancien sondage des commandes : une seule boucle dans tout le back-office. */
const STAFF_NOTIFICATIONS_POLL_MS = 30_000;

export const STAFF_NOTIFICATIONS_QUERY_KEY = ["staff-notifications"] as const;

/**
 * Notifications du membre du personnel connecté.
 *
 * Remplace le calcul dérivé des commandes : la pastille compte désormais des non-lues propres à
 * l'utilisateur, servies par le serveur. Pas de paramètre de langue — la charge utile ne contient aucun
 * libellé traduit, seulement des codes de statut que le front localise déjà.
 */
export function useStaffNotifications() {
  return useQuery({
    queryKey: STAFF_NOTIFICATIONS_QUERY_KEY,
    queryFn: getStaffNotifications,
    refetchInterval: STAFF_NOTIFICATIONS_POLL_MS,
    refetchIntervalInBackground: true,
  });
}
