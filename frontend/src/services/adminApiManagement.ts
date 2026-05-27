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
