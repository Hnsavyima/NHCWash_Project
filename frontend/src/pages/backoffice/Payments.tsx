import { useCallback, useEffect, useMemo, useState } from "react";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import { orderPaymentBadge } from "@/components/backoffice/OrderBackofficeDisplay";
import { ArrowDownLeft, ArrowUpRight } from "lucide-react";
import { ApiError } from "@/lib/api";
import { getAdminPayments } from "@/services/adminPayments";
import { Pagination } from "@/components/ui/pagination";
import type { PaymentDto } from "@/types";
import { useTranslation } from "react-i18next";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";

type LedgerRow = {
  id: string;
  orderRef: string;
  date: string;
  amount: number;
  type: "collection" | "refund";
  status: "SUCCEEDED" | "PENDING" | "FAILED" | "REFUNDED" | string;
};

function parseAmount(p: PaymentDto): number {
  const a = p.amount as unknown;
  if (typeof a === "number" && Number.isFinite(a)) return Math.abs(a);
  const n = parseFloat(String(a));
  return Number.isFinite(n) ? Math.abs(n) : 0;
}

function formatDate(iso: string | null | undefined, locale: string) {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return "—";
  return d.toLocaleString(locale, {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

/** Échec de chargement sans message serveur : traduit à l'affichage, pas au moment de l'erreur. */
const GENERIC_LOAD_ERROR = "__generic_load_error__";

function ledgerRowFromPayment(p: PaymentDto): LedgerRow {
  const st = (p.status || "").toUpperCase();
  const isRefund = st === "REFUNDED";
  return {
    id: p.providerTxId?.trim() ? String(p.providerTxId) : `PAY-${p.id}`,
    orderRef: `CMD-${String(p.orderId).padStart(3, "0")}`,
    date: p.paidAt ?? p.createdAt ?? "",
    amount: parseAmount(p),
    type: isRefund ? "refund" : "collection",
    status: st,
  };
}

export default function Payments() {
  const { t, i18n } = useTranslation();
  const dateLocale = dateLocaleFromI18n(i18n.language);
  const [payments, setPayments] = useState<PaymentDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [currentPage, setCurrentPage] = useState(1);

  const load = useCallback(async () => {
    setError(null);
    setLoading(true);
    try {
      const data = await getAdminPayments();
      setPayments(data);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : GENERIC_LOAD_ERROR);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const { encaissements, remboursements } = useMemo(() => {
    let e = 0;
    let r = 0;
    for (const p of payments) {
      const st = (p.status || "").toUpperCase();
      const amt = parseAmount(p);
      if (st === "SUCCEEDED") e += amt;
      if (st === "REFUNDED") r += amt;
    }
    return { encaissements: e, remboursements: r };
  }, [payments]);

  const errorText = error === GENERIC_LOAD_ERROR ? t("backoffice.paymentsPage.loadError") : error;

  const filteredData = payments;

  useEffect(() => {
    setCurrentPage(1);
  }, [payments.length]);

  const ITEMS_PER_PAGE = 10;
  const totalPages = Math.ceil(filteredData.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(currentPage, totalPages || 1));
  const paginatedData = filteredData.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  return (
    <BackOfficeLayout>
      <div className="space-y-6">
        <div>
          <h1 className="font-display text-2xl font-bold text-foreground">{t("sidebar.payments")}</h1>
          <p className="text-sm text-muted-foreground">{t("backoffice.paymentsPage.subtitle")}</p>
        </div>

        <DataFetchState loading={loading} error={errorText} empty={false}>
          {!loading && !error ? (
            <>
              <div className="grid gap-4 sm:grid-cols-2">
                <div className="rounded-xl border border-border bg-card p-5 shadow-card">
                  <div className="flex items-center gap-2 text-sm text-muted-foreground">
                    <ArrowDownLeft className="h-4 w-4 text-success" />
                    {t("backoffice.paymentsPage.totalCollected")}
                  </div>
                  <p className="mt-2 font-display text-2xl font-bold tabular-nums text-foreground">{encaissements.toFixed(2)} €</p>
                </div>
                <div className="rounded-xl border border-border bg-card p-5 shadow-card">
                  <div className="flex items-center gap-2 text-sm text-muted-foreground">
                    <ArrowUpRight className="h-4 w-4 text-destructive" />
                    {t("backoffice.paymentsPage.totalRefunded")}
                  </div>
                  <p className="mt-2 font-display text-2xl font-bold tabular-nums text-foreground">{remboursements.toFixed(2)} €</p>
                </div>
              </div>

              {payments.length === 0 ? (
                <p className="py-14 text-center text-sm text-muted-foreground">{t("backoffice.reportsPage.noData")}</p>
              ) : (
                <div className="overflow-hidden rounded-xl border border-border bg-card shadow-card">
                  <div className="overflow-x-auto">
                    <table className="w-full min-w-[800px] text-left text-sm">
                      <thead>
                        <tr className="border-b border-border bg-muted/40 text-xs font-medium uppercase tracking-wider text-muted-foreground">
                          <th className="px-6 py-3">{t("backoffice.paymentsPage.colTransaction")}</th>
                          <th className="px-6 py-3">{t("backoffice.ordersManagement.command")}</th>
                          <th className="px-6 py-3">{t("backoffice.date")}</th>
                          <th className="px-6 py-3 text-right">{t("backoffice.paymentsPage.colAmount")}</th>
                          <th className="px-6 py-3">{t("backoffice.timeSlots.colType")}</th>
                          <th className="px-6 py-3">{t("backoffice.status")}</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-border">
                        {paginatedData.map((p) => {
                          const row = ledgerRowFromPayment(p);
                          return (
                            <tr key={p.id} className="transition-colors hover:bg-muted/30">
                              <td className="px-6 py-4 font-mono text-xs font-medium">{row.id}</td>
                              <td className="px-6 py-4 font-mono text-xs">{row.orderRef}</td>
                              <td className="whitespace-nowrap px-6 py-4 text-muted-foreground">{formatDate(row.date, dateLocale)}</td>
                              <td
                                className={`px-6 py-4 text-right font-semibold tabular-nums ${
                                  row.type === "refund" ? "text-destructive" : "text-foreground"
                                }`}
                              >
                                {row.type === "refund" ? "−" : "+"}
                                {row.amount.toFixed(2)} €
                              </td>
                              <td className="px-6 py-4">
                                <span className={row.type === "collection" ? "text-foreground" : "text-muted-foreground"}>
                                  {t(row.type === "refund" ? "backoffice.paymentsPage.typeRefund" : "backoffice.paymentsPage.typeCollection")}
                                </span>
                              </td>
                              <td className="px-6 py-4">{orderPaymentBadge(row.status, t)}</td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>
                  {totalPages > 1 ? (
                    <div className="mt-4 border-t border-gray-100 pt-4 pb-2 dark:border-gray-800">
                      <Pagination
                        className="border-t-0 bg-transparent"
                        currentPage={page}
                        totalPages={totalPages}
                        onPageChange={setCurrentPage}
                      />
                    </div>
                  ) : null}
                </div>
              )}
            </>
          ) : null}
        </DataFetchState>
      </div>
    </BackOfficeLayout>
  );
}
