import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { getStaffOrders } from "@/services/orders";

const STAFF_POLL_MS = 30_000;

export function useStaffOrders() {
  const { i18n } = useTranslation();
  const lang = (i18n.language || "fr").slice(0, 2);
  return useQuery({
    queryKey: ["staff-orders", lang],
    queryFn: () => getStaffOrders(lang),
    refetchInterval: STAFF_POLL_MS,
    refetchIntervalInBackground: true,
  });
}
