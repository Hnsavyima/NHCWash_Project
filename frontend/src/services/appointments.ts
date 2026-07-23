import { apiRequest } from "@/lib/api";
import type { AppointmentBookingPayload, AppointmentDto } from "@/types";

export async function bookAppointment(payload: AppointmentBookingPayload): Promise<AppointmentDto> {
  return apiRequest<AppointmentDto>("/appointments", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export async function getMyAppointments(): Promise<AppointmentDto[]> {
  return apiRequest<AppointmentDto[]>("/appointments/me");
}
