import { apiRequest } from "@/lib/api";
import type { MyReviewDto, ReviewRequestPayload, ReviewWallDto } from "@/types";

/** Public wall + summary (works logged-out). */
export async function getPublicReviews(page = 0, size = 10): Promise<ReviewWallDto> {
  const q = new URLSearchParams({ page: String(page), size: String(size) });
  return apiRequest<ReviewWallDto>(`/reviews?${q.toString()}`, { skipAuth: true });
}

export async function getMyReview(): Promise<MyReviewDto> {
  return apiRequest<MyReviewDto>("/reviews/me");
}

export async function createReview(body: ReviewRequestPayload): Promise<MyReviewDto> {
  return apiRequest<MyReviewDto>("/reviews", { method: "POST", body: JSON.stringify(body) });
}

export async function updateReview(body: ReviewRequestPayload): Promise<MyReviewDto> {
  return apiRequest<MyReviewDto>("/reviews/me", { method: "PUT", body: JSON.stringify(body) });
}

export async function deleteReview(): Promise<void> {
  await apiRequest<void>("/reviews/me", { method: "DELETE" });
}
