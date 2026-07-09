import { apiRequest } from "@/lib/api";
import type {
  RecurringSlotTemplateDto,
  RecurringSlotTemplatePayload,
  SeedStandardWeekPayload,
  SeedStandardWeekResultDto,
} from "@/types";

export async function getSlotTemplates(): Promise<RecurringSlotTemplateDto[]> {
  return apiRequest<RecurringSlotTemplateDto[]>("/admin/slot-templates");
}

export async function createSlotTemplate(
  payload: RecurringSlotTemplatePayload,
): Promise<RecurringSlotTemplateDto> {
  return apiRequest<RecurringSlotTemplateDto>("/admin/slot-templates", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export async function updateSlotTemplate(
  id: number,
  payload: RecurringSlotTemplatePayload,
): Promise<RecurringSlotTemplateDto> {
  return apiRequest<RecurringSlotTemplateDto>(`/admin/slot-templates/${id}`, {
    method: "PUT",
    body: JSON.stringify(payload),
  });
}

export async function deleteSlotTemplate(id: number): Promise<void> {
  await apiRequest<void>(`/admin/slot-templates/${id}`, {
    method: "DELETE",
  });
}

export async function seedStandardWeek(
  payload: SeedStandardWeekPayload = {},
): Promise<SeedStandardWeekResultDto> {
  return apiRequest<SeedStandardWeekResultDto>("/admin/slot-templates/seed-standard-week", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}
