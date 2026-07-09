import { apiRequest } from "@/lib/api";
import type { ClosurePeriodDto, ClosurePeriodPayload } from "@/types";

export async function getClosurePeriods(): Promise<ClosurePeriodDto[]> {
  return apiRequest<ClosurePeriodDto[]>("/admin/closure-periods");
}

export async function createClosurePeriod(
  payload: ClosurePeriodPayload,
): Promise<ClosurePeriodDto> {
  return apiRequest<ClosurePeriodDto>("/admin/closure-periods", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export async function deleteClosurePeriod(id: number): Promise<void> {
  await apiRequest<void>(`/admin/closure-periods/${id}`, {
    method: "DELETE",
  });
}
