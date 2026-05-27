import { apiRequest } from "@/lib/api";
import type { TimeSlotDeleteResultDto, TimeSlotDto } from "@/types";

export async function getAdminTimeSlots(): Promise<TimeSlotDto[]> {
  return apiRequest<TimeSlotDto[]>("/admin/timeslots");
}

export interface TimeSlotBatchPayload {
  date: string;
  startTime: string;
  endTime: string;
  intervalMinutes: number;
  capacity: number;
  type: "PICKUP" | "DELIVERY";
}

export async function generateTimeSlotsBatch(payload: TimeSlotBatchPayload): Promise<TimeSlotDto[]> {
  return apiRequest<TimeSlotDto[]>("/admin/timeslots/batch", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export interface TimeSlotUpdatePayload {
  capacityMax?: number;
  active?: boolean;
}

export async function updateTimeSlot(id: number, payload: TimeSlotUpdatePayload): Promise<TimeSlotDto> {
  return apiRequest<TimeSlotDto>(`/admin/timeslots/${id}`, {
    method: "PUT",
    body: JSON.stringify(payload),
  });
}

export async function deleteTimeSlot(id: number): Promise<TimeSlotDeleteResultDto> {
  return apiRequest<TimeSlotDeleteResultDto>(`/admin/timeslots/${id}`, {
    method: "DELETE",
  });
}
