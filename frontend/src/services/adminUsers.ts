import { apiRequest } from "@/lib/api";

export type AdminUserRowDto = {
  id: number;
  email: string;
  firstName: string;
  lastName: string;
  phone?: string | null;
  preferredLanguage?: string | null;
  roles: string[];
  /** EMPLOYEE sub-role (RECEPTION / LIVRAISON); null for clients/admins. */
  subRole?: string | null;
  active: boolean;
  /** Soft-deleted (archived) user */
  isDeleted: boolean;
  /** ISO date-time when the account was soft-deleted (optional on older payloads). */
  deletedAt?: string | null;
  /** Admin suspension message shown to the user at login. */
  suspensionReason?: string | null;
};

export type AdminUserCreatePayload = {
  firstName: string;
  lastName: string;
  email: string;
  phone?: string;
  preferredLanguage?: string;
  /** "CLIENT" or "EMPLOYEE" (defaults to CLIENT server-side). */
  role?: string;
  /** Required when role is EMPLOYEE: "RECEPTION" | "LIVRAISON". */
  subRole?: string;
};

export type AdminUserUpdatePayload = {
  firstName: string;
  lastName: string;
  phone?: string;
  preferredLanguage?: string;
  /** Applied only to EMPLOYEE accounts. */
  subRole?: string;
};

export async function getAdminUsers(): Promise<AdminUserRowDto[]> {
  return apiRequest<AdminUserRowDto[]>("/admin/users");
}

export async function createAdminUser(payload: AdminUserCreatePayload): Promise<AdminUserRowDto> {
  const phone = (payload.phone ?? "").trim();
  return apiRequest<AdminUserRowDto>("/admin/users", {
    method: "POST",
    body: JSON.stringify({
      firstName: payload.firstName.trim(),
      lastName: payload.lastName.trim(),
      email: payload.email.trim(),
      phone: phone || undefined,
      preferredLanguage: payload.preferredLanguage || undefined,
      role: payload.role || undefined,
      subRole: payload.subRole || undefined,
    }),
  });
}

export async function updateAdminUser(
  userId: number,
  payload: AdminUserUpdatePayload,
): Promise<AdminUserRowDto> {
  const phone = (payload.phone ?? "").trim();
  return apiRequest<AdminUserRowDto>(`/admin/users/${userId}`, {
    method: "PATCH",
    body: JSON.stringify({
      firstName: payload.firstName.trim(),
      lastName: payload.lastName.trim(),
      phone: phone || undefined,
      preferredLanguage: payload.preferredLanguage || undefined,
      subRole: payload.subRole || undefined,
    }),
  });
}

export async function resetAdminUserPassword(userId: number): Promise<void> {
  await apiRequest<void>(`/admin/users/${userId}/reset-password`, { method: "POST" });
}

export async function patchAdminUserActive(
  userId: number,
  active: boolean,
  reason?: string | null
): Promise<AdminUserRowDto> {
  const body: { active: boolean; reason?: string } = { active };
  if (!active && reason != null && String(reason).trim() !== "") {
    body.reason = String(reason).trim();
  }
  return apiRequest<AdminUserRowDto>(`/admin/users/${userId}/active`, {
    method: "PATCH",
    body: JSON.stringify(body),
  });
}

export async function deleteAdminUserSoft(userId: number): Promise<AdminUserRowDto> {
  return apiRequest<AdminUserRowDto>(`/admin/users/${userId}`, {
    method: "DELETE",
  });
}

export async function postAdminUserRestore(userId: number): Promise<AdminUserRowDto> {
  return apiRequest<AdminUserRowDto>(`/admin/users/${userId}/restore`, {
    method: "POST",
  });
}
