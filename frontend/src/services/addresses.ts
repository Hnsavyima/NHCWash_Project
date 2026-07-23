import { apiRequest } from "@/lib/api";
import type { UserAddress, UserAddressCreatePayload } from "@/types";

export async function getAddresses(): Promise<UserAddress[]> {
  return apiRequest<UserAddress[]>("/addresses");
}

export async function createAddress(payload: UserAddressCreatePayload): Promise<UserAddress> {
  return apiRequest<UserAddress>("/addresses", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export async function deleteAddress(id: number): Promise<void> {
  await apiRequest<void>(`/addresses/${id}`, { method: "DELETE" });
}

export async function setDefaultAddress(id: number): Promise<UserAddress> {
  return apiRequest<UserAddress>(`/addresses/${id}/default`, {
    method: "PUT",
  });
}
