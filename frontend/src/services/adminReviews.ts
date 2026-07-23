import { apiRequest } from "@/lib/api";
import type { ReviewAdminDto } from "@/types";

export async function getAdminReviews(status?: string): Promise<ReviewAdminDto[]> {
  const q = status ? `?${new URLSearchParams({ status }).toString()}` : "";
  return apiRequest<ReviewAdminDto[]>(`/admin/reviews${q}`);
}

export async function hideReview(id: number, reason?: string): Promise<ReviewAdminDto> {
  return apiRequest<ReviewAdminDto>(`/admin/reviews/${id}/hide`, {
    method: "PATCH",
    body: JSON.stringify({ reason: reason && reason.trim() ? reason.trim() : null }),
  });
}

export async function unhideReview(id: number): Promise<ReviewAdminDto> {
  return apiRequest<ReviewAdminDto>(`/admin/reviews/${id}/unhide`, { method: "PATCH" });
}
