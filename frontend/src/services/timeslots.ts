import { apiRequest } from "@/lib/api";
import type { TimeSlotDto } from "@/types";

export async function getTimeSlots(type: "PICKUP" | "DELIVERY"): Promise<TimeSlotDto[]> {
  const q = new URLSearchParams({ type });
  return apiRequest<TimeSlotDto[]>(`/timeslots?${q.toString()}`);
}

/** Optional `date` (yyyy-MM-dd) filters slots to that local calendar day. */
export async function getTimeSlotsForDate(
  type: "PICKUP" | "DELIVERY",
  date: string
): Promise<TimeSlotDto[]> {
  const q = new URLSearchParams({ type, date });
  return apiRequest<TimeSlotDto[]>(`/timeslots?${q.toString()}`);
}
