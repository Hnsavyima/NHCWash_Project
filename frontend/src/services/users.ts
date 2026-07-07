import { apiRequest, apiRequestBlob } from "@/lib/api";
import type { User, UserProfilePatchPayload, UserUpdatePayload } from "@/types";

/** GDPR right of access: downloads all personal data held about the user as a JSON blob. */
export async function exportMyData(): Promise<Blob> {
  return apiRequestBlob("/users/me/export");
}

/** Normalize Spring/Jackson quirks (e.g. roles as JSON array from Set). */
function normalizeUser(raw: User & { languagePreference?: string | null }): User {
  const roles = raw.roles;
  const list = Array.isArray(roles) ? roles : roles != null ? [String(roles)] : [];
  const preferredLanguage =
    raw.preferredLanguage ?? raw.languagePreference ?? null;
  return {
    ...raw,
    id: Number(raw.id),
    roles: list,
    preferredLanguage,
  };
}

export async function getMe(): Promise<User> {
  const u = await apiRequest<User>("/users/me");
  return normalizeUser(u);
}

export async function updateMe(payload: UserUpdatePayload): Promise<User> {
  const u = await apiRequest<User>("/users/me", {
    method: "PUT",
    body: JSON.stringify(payload),
  });
  return normalizeUser(u);
}

export async function patchUserMe(payload: UserProfilePatchPayload): Promise<User> {
  const u = await apiRequest<User>("/users/me", {
    method: "PATCH",
    body: JSON.stringify(payload),
  });
  return normalizeUser(u);
}

/** PATCH /api/users/me/language — persists FR / EN / NL / DE. */
export async function patchMyLanguage(preferredLanguage: string): Promise<User> {
  const u = await apiRequest<User>("/users/me/language", {
    method: "PATCH",
    body: JSON.stringify({ preferredLanguage }),
  });
  return normalizeUser(u);
}

export async function patchMyAvatar(file: File): Promise<User> {
  const fd = new FormData();
  fd.append("avatar", file);
  const u = await apiRequest<User>("/users/me/avatar", {
    method: "PATCH",
    body: fd,
  });
  return normalizeUser(u);
}

export async function deleteMyAvatar(): Promise<User> {
  const u = await apiRequest<User>("/users/me/avatar", { method: "DELETE" });
  return normalizeUser(u);
}

/** GDPR soft delete (client only). Returns 204 with no body. */
export async function deleteMyAccount(): Promise<void> {
  await apiRequest<void>("/users/me", { method: "DELETE" });
}

/** Placeholder — backend endpoint not implemented yet. */
export async function patchMyPassword(payload: {
  currentPassword: string;
  newPassword: string;
}): Promise<void> {
  await apiRequest("/users/me/password", {
    method: "PATCH",
    body: JSON.stringify(payload),
  });
}
