import { apiRequest } from "@/lib/api";
import type { StaffNotificationListDto } from "@/types";

/**
 * Mes notifications back-office : les 15 plus récentes + mon compteur de non-lues.
 *
 * Le destinataire n'est pas un paramètre — le serveur le déduit du JWT.
 */
export async function getStaffNotifications(): Promise<StaffNotificationListDto> {
  return apiRequest<StaffNotificationListDto>("/employee/notifications");
}

/** Marque UNE de mes notifications lue (idempotent). Retourne mon compteur après opération. */
export async function markStaffNotificationRead(id: number): Promise<{ unreadCount: number }> {
  return apiRequest<{ unreadCount: number }>(`/employee/notifications/${id}/read`, { method: "PATCH" });
}

/** Marque toutes mes notifications lues. Retourne mon compteur après opération (0). */
export async function markAllStaffNotificationsRead(): Promise<{ unreadCount: number }> {
  return apiRequest<{ unreadCount: number }>("/employee/notifications/read-all", { method: "PATCH" });
}
