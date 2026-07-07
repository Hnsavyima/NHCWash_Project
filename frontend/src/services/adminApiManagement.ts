import { apiRequest, apiRequestBlob } from "@/lib/api";
import type { ApiKeyListItemDto, CreateApiKeyResponseDto } from "@/types";

export async function listAdminApiKeys(): Promise<ApiKeyListItemDto[]> {
  return apiRequest<ApiKeyListItemDto[]>("/admin/keys");
}

export async function createAdminApiKey(name: string): Promise<CreateApiKeyResponseDto> {
  return apiRequest<CreateApiKeyResponseDto>("/admin/keys", {
    method: "POST",
    body: JSON.stringify({ name }),
  });
}

export async function deleteAdminApiKey(id: number): Promise<void> {
  await apiRequest<void>(`/admin/keys/${id}`, { method: "DELETE" });
}

export async function downloadAdminBackupJson(): Promise<Blob> {
  return apiRequestBlob("/admin/backup/export");
}

export interface BackupImportSummary {
  schema: string;
  settingsUpdated: boolean;
  categoriesCreated: number;
  servicesImported: number;
  usersSkipped: number;
  ordersSkipped: number;
  note: string;
}

/** Restore settings + service catalogue from a nhcwash-backup-v1 JSON file (admin). */
export async function importAdminBackupJson(file: File): Promise<BackupImportSummary> {
  const form = new FormData();
  form.append("file", file);
  return apiRequest<BackupImportSummary>("/admin/backup/import", {
    method: "POST",
    body: form,
  });
}
