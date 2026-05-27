import { apiRequest } from "@/lib/api";

export type AdminUserRowDto = {
  id: number;
  email: string;
  firstName: string;
  lastName: string;
  roles: string[];
  active: boolean;
  /** Soft-deleted (archived) user */
  isDeleted: boolean;
  /** ISO date-time when the account was soft-deleted (optional on older payloads). */
  deletedAt?: string | null;
  /** Admin suspension message shown to the user at login. */
  suspensionReason?: string | null;
};

export async function getAdminUsers(): Promise<AdminUserRowDto[]> {
  return apiRequest<AdminUserRowDto[]>("/admin/users");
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
