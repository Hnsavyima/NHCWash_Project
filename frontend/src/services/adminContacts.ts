import { apiRequest } from "@/lib/api";
import type { ContactMessageDto } from "@/types";

/** All contact messages, newest first (admin). */
export async function getAdminContacts(): Promise<ContactMessageDto[]> {
  return apiRequest<ContactMessageDto[]>("/admin/contacts");
}

/** Mark a contact message as read (idempotent). Returns the updated message. */
export async function markAdminContactRead(id: number): Promise<ContactMessageDto> {
  return apiRequest<ContactMessageDto>(`/admin/contacts/${id}/read`, { method: "PATCH" });
}
