import { apiRequest } from "@/lib/api";
import type { PaymentDto } from "@/types";

export async function getAdminPayments(): Promise<PaymentDto[]> {
  return apiRequest<PaymentDto[]>("/admin/payments");
}
