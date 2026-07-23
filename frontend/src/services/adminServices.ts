import { apiRequest } from "@/lib/api";
import type { ServiceCategoryDto, ServiceDto, ServiceUpsertPayload } from "@/types";

export async function getAdminServices(lang = "fr"): Promise<ServiceDto[]> {
  const q = new URLSearchParams({ lang });
  return apiRequest<ServiceDto[]>(`/admin/services?${q.toString()}`);
}

export async function getAdminServiceCategories(lang = "fr"): Promise<ServiceCategoryDto[]> {
  const q = new URLSearchParams({ lang });
  return apiRequest<ServiceCategoryDto[]>(`/admin/services/meta/categories?${q.toString()}`);
}

export async function createAdminService(payload: ServiceUpsertPayload, lang = "fr"): Promise<ServiceDto> {
  const q = new URLSearchParams({ lang });
  return apiRequest<ServiceDto>(`/admin/services?${q.toString()}`, {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export async function updateAdminService(
  id: number,
  payload: ServiceUpsertPayload,
  lang = "fr",
): Promise<ServiceDto> {
  const q = new URLSearchParams({ lang });
  return apiRequest<ServiceDto>(`/admin/services/${id}?${q.toString()}`, {
    method: "PUT",
    body: JSON.stringify(payload),
  });
}

export async function patchAdminServiceActive(serviceId: number, active: boolean, lang = "fr"): Promise<ServiceDto> {
  const q = new URLSearchParams({ lang });
  return apiRequest<ServiceDto>(`/admin/services/${serviceId}/active?${q.toString()}`, {
    method: "PATCH",
    body: JSON.stringify({ active }),
  });
}
