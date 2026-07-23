import { apiRequest } from "@/lib/api";

export type StaffPlanningAppointmentDto = {
  id: number;
  orderId: number;
  appointmentType: string;
  status: string;
  slotStartAt: string | null;
  slotEndAt: string | null;
  slotType: string | null;
  clientName: string | null;
  addressSummary: string | null;
  fulfillmentMode?: string | null;
};

export async function getStaffPlanningAppointments(): Promise<StaffPlanningAppointmentDto[]> {
  return apiRequest<StaffPlanningAppointmentDto[]>("/employee/planning/appointments");
}

export async function rescheduleStaffAppointment(
  appointmentId: number,
  newDate: string,
  newTimeSlotId: number
): Promise<StaffPlanningAppointmentDto> {
  return apiRequest<StaffPlanningAppointmentDto>(`/employee/appointments/${appointmentId}/reschedule`, {
    method: "PATCH",
    body: JSON.stringify({ newDate, newTimeSlotId }),
  });
}
