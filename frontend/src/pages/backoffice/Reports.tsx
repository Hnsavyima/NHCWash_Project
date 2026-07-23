import { useCallback, useEffect, useMemo, useState } from "react";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import { Button } from "@/components/ui/button";
import { Download, Euro, FileText, PackageCheck, Users } from "lucide-react";
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { ApiError } from "@/lib/api";
import { getAdminPayments } from "@/services/adminPayments";
import { getAdminUsers, type AdminUserRowDto } from "@/services/adminUsers";
import { getStaffOrders } from "@/services/orders";
import type { OrderDto, PaymentDto } from "@/types";
import { useTranslation } from "react-i18next";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";

const KPI_COLORS = {
  revenue: "text-primary",
  orders: "text-emerald-600",
  users: "text-amber-600",
};

const PIE_PALETTE = [
  "hsl(215, 90%, 42%)",
  "hsl(155, 60%, 42%)",
  "hsl(38, 92%, 50%)",
  "hsl(280, 55%, 48%)",
  "hsl(14, 80%, 52%)",
  "hsl(214, 20%, 55%)",
];

function parsePaymentAmount(p: PaymentDto): number {
  const a = p.amount as unknown;
  if (typeof a === "number" && Number.isFinite(a)) return a;
  const n = parseFloat(String(a));
  return Number.isFinite(n) ? n : 0;
}

function paymentTimestamp(p: PaymentDto): number | null {
  const raw = p.paidAt ?? p.createdAt;
  if (!raw) return null;
  const t = new Date(raw).getTime();
  return Number.isNaN(t) ? null : t;
}

function csvCell(value: string | number): string {
  const s = String(value);
  if (/[",\n\r]/.test(s)) return `"${s.replace(/"/g, '""')}"`;
  return s;
}

function chartLocaleFromLang(lang: string | undefined): string {
  const base = (lang ?? "fr").split("-")[0]?.toLowerCase() ?? "fr";
  if (base === "en") return "en-US";
  return dateLocaleFromI18n(lang);
}

export default function Reports() {
  const { t, i18n } = useTranslation();
  const [orders, setOrders] = useState<OrderDto[]>([]);
  const [payments, setPayments] = useState<PaymentDto[]>([]);
  const [users, setUsers] = useState<AdminUserRowDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const chartLocale = useMemo(() => chartLocaleFromLang(i18n.language), [i18n.language]);

  const lang = (i18n.language || "fr").slice(0, 2);
  const load = useCallback(async () => {
    setError(null);
    setLoading(true);
    try {
      const [o, p, u] = await Promise.all([getStaffOrders(lang), getAdminPayments(), getAdminUsers()]);
      setOrders(o);
      setPayments(p);
      setUsers(u);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : t("backoffice.reportsPage.loadError"));
    } finally {
      setLoading(false);
    }
  }, [t, lang]);

  useEffect(() => {
    void load();
  }, [load]);

  const now = Date.now();
  const thirtyDaysMs = 30 * 24 * 60 * 60 * 1000;
  const cutoff30 = now - thirtyDaysMs;

  const { revenue30d, deliveredCount, activeUsersCount } = useMemo(() => {
    let rev = 0;
    for (const p of payments) {
      if ((p.status || "").toUpperCase() !== "SUCCEEDED") continue;
      const ts = paymentTimestamp(p);
      if (ts == null || ts < cutoff30) continue;
      rev += parsePaymentAmount(p);
    }
    const delivered = orders.filter((o) => o.status === "DELIVERED").length;
    const activeUsers = users.filter((u) => u.active).length;
    return { revenue30d: rev, deliveredCount: delivered, activeUsersCount: activeUsers };
  }, [payments, orders, users, cutoff30]);

  const revenueByMonth = useMemo(() => {
    const buckets: { key: string; month: string; revenue: number }[] = [];
    for (let i = 5; i >= 0; i--) {
      const d = new Date();
      d.setDate(1);
      d.setMonth(d.getMonth() - i);
      const y = d.getFullYear();
      const m = d.getMonth();
      const key = `${y}-${String(m + 1).padStart(2, "0")}`;
      const month = d.toLocaleDateString(chartLocale, { month: "short" });
      buckets.push({ key, month, revenue: 0 });
    }
    const keyToIdx = new Map(buckets.map((b, i) => [b.key, i]));
    for (const p of payments) {
      if ((p.status || "").toUpperCase() !== "SUCCEEDED") continue;
      const ts = paymentTimestamp(p);
      if (ts == null) continue;
      const d = new Date(ts);
      const key = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;
      const idx = keyToIdx.get(key);
      if (idx == null) continue;
      buckets[idx].revenue += parsePaymentAmount(p);
    }
    return buckets;
  }, [payments, chartLocale]);

  const popularServices = useMemo(() => {
    const other = t("backoffice.reportsPage.otherService");
    const counts = new Map<string, number>();
    for (const o of orders) {
      for (const it of o.items) {
        const name = it.resolvedServiceName || it.serviceName || other;
        counts.set(name, (counts.get(name) ?? 0) + (it.quantity || 0));
      }
    }
    const total = [...counts.values()].reduce((a, b) => a + b, 0);
    if (total === 0) return [] as { rawName: string; name: string; value: number; color: string }[];
    const entries = [...counts.entries()].sort((a, b) => b[1] - a[1]);
    return entries.map(([rawName, qty], idx) => ({
      rawName,
      name: rawName,
      value: Math.round((qty / total) * 1000) / 10,
      color: PIE_PALETTE[idx % PIE_PALETTE.length],
    }));
  }, [orders, t]);

  const hasAnyData = orders.length > 0 || payments.length > 0 || users.length > 0;

  const revenueFormatted = useMemo(
    () =>
      revenue30d.toLocaleString(chartLocale, {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2,
      }),
    [revenue30d, chartLocale],
  );

  const handleExportCSV = useCallback(() => {
    const lines: string[] = [];
    const pushRow = (cells: (string | number)[]) => lines.push(cells.map(csvCell).join(","));

    lines.push(csvCell(t("backoffice.reportsPage.sectionKpi")));
    pushRow([t("backoffice.reportsPage.colMetric"), t("backoffice.reportsPage.colValue")]);
    pushRow([t("backoffice.reportsPage.kpiRevenue"), revenueFormatted]);
    pushRow([t("backoffice.reportsPage.kpiDelivered"), deliveredCount]);
    pushRow([t("backoffice.reportsPage.kpiActiveUsers"), activeUsersCount]);
    lines.push("");
    lines.push(csvCell(t("backoffice.reportsPage.sectionRevenue")));
    pushRow([t("backoffice.reportsPage.colMonth"), t("backoffice.reportsPage.colRevenue")]);
    for (const row of revenueByMonth) {
      pushRow([row.month, row.revenue]);
    }
    lines.push("");
    lines.push(csvCell(t("backoffice.reportsPage.sectionServices")));
    pushRow([t("backoffice.reportsPage.colService"), t("backoffice.reportsPage.colShare")]);
    for (const row of popularServices) {
      pushRow([row.name, row.value]);
    }

    const BOM = "\uFEFF";
    const blob = new Blob([BOM + lines.join("\r\n")], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = t("backoffice.reportsPage.csvFilename");
    a.rel = "noopener";
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  }, [
    t,
    revenueFormatted,
    deliveredCount,
    activeUsersCount,
    revenueByMonth,
    popularServices,
  ]);

  const handleExportPDF = useCallback(() => {
    window.print();
  }, []);

  const exportDisabled = loading || !!error || !hasAnyData;
  const tooltipRevenueLabel = t("backoffice.reportsPage.csvCa");
  const tooltipShareLabel = t("backoffice.reportsPage.csvShare");

  return (
    <BackOfficeLayout>
      <div
        className="relative space-y-6 print:space-y-4 print:p-0 [-webkit-print-color-adjust:exact] [print-color-adjust:exact]"
      >
        <div className="space-y-6 pr-0 print:space-y-4 print:p-0 print:pr-0 sm:pr-44">
          <div className="hidden print:mb-6 print:block print:break-inside-avoid print:border-b print:border-border print:pb-4">
            <h1 className="font-display text-2xl font-bold text-foreground">
              {t("backoffice.reportsPage.printDocumentTitle")}
            </h1>
            <p className="text-sm text-muted-foreground">
              {t("backoffice.reportsPage.printGeneratedOn", {
                date: new Date().toLocaleDateString(chartLocale, { dateStyle: "long" }),
              })}
            </p>
          </div>

          <div className="max-w-[calc(100%-10rem)] print:hidden sm:max-w-none">
            <h1 className="font-display text-2xl font-bold text-foreground">
              {t("backoffice.reportsPage.title")}
            </h1>
            <p className="text-sm text-muted-foreground">{t("backoffice.reportsPage.subtitle")}</p>
          </div>

          <DataFetchState
            loading={loading}
            error={error}
            empty={!hasAnyData}
            emptyMessage={t("backoffice.reportsPage.noData")}
          >
            <div className="flex flex-col gap-6 print:gap-4">
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 print:mb-8 print:grid print:grid-cols-3 print:gap-4">
                <div className="rounded-xl border border-border bg-card p-5 shadow-card print:break-inside-avoid print:p-3 print:shadow-none">
                  <div className="flex items-center justify-between">
                    <span className="text-sm text-muted-foreground print:text-xs">
                      {t("backoffice.reportsPage.kpiRevenue")}
                    </span>
                    <Euro className={`h-5 w-5 print:hidden ${KPI_COLORS.revenue}`} />
                  </div>
                  <p className="mt-2 font-display text-2xl font-bold text-foreground print:text-xl">
                    {revenueFormatted} €
                  </p>
                  <p className="mt-1 text-xs text-muted-foreground print:text-[10px]">
                    {t("backoffice.reportsPage.kpiRevenueHint")}
                  </p>
                </div>
                <div className="rounded-xl border border-border bg-card p-5 shadow-card print:break-inside-avoid print:p-3 print:shadow-none">
                  <div className="flex items-center justify-between">
                    <span className="text-sm text-muted-foreground print:text-xs">
                      {t("backoffice.reportsPage.kpiDelivered")}
                    </span>
                    <PackageCheck className={`h-5 w-5 print:hidden ${KPI_COLORS.orders}`} />
                  </div>
                  <p className="mt-2 font-display text-2xl font-bold text-foreground print:text-xl">
                    {deliveredCount}
                  </p>
                  <p className="mt-1 text-xs text-muted-foreground print:text-[10px]">
                    {t("backoffice.reportsPage.kpiDeliveredHint")}
                  </p>
                </div>
                <div className="rounded-xl border border-border bg-card p-5 shadow-card sm:col-span-2 lg:col-span-1 print:col-span-1 print:break-inside-avoid print:p-3 print:shadow-none">
                  <div className="flex items-center justify-between">
                    <span className="text-sm text-muted-foreground print:text-xs">
                      {t("backoffice.reportsPage.kpiActiveUsers")}
                    </span>
                    <Users className={`h-5 w-5 print:hidden ${KPI_COLORS.users}`} />
                  </div>
                  <p className="mt-2 font-display text-2xl font-bold text-foreground print:text-xl">
                    {activeUsersCount}
                  </p>
                  <p className="mt-1 text-xs text-muted-foreground print:text-[10px]">
                    {t("backoffice.reportsPage.kpiActiveUsersHint")}
                  </p>
                </div>
              </div>

              <div className="grid gap-6 lg:grid-cols-5 print:grid print:grid-cols-2 print:gap-6">
                <div className="rounded-xl border border-border bg-card p-6 shadow-card lg:col-span-3 print:col-span-1 print:break-inside-avoid print:p-3 print:shadow-none">
                  <h2 className="font-display text-base font-semibold text-foreground print:text-sm">
                    {t("backoffice.reportsPage.chartRevenueTitle")}
                  </h2>
                  <p className="text-sm text-muted-foreground print:text-xs">
                    {t("backoffice.reportsPage.chartRevenueSubtitle")}
                  </p>
                  <div className="mt-6 h-72 w-full print:mt-3 print:h-56 print:break-inside-avoid">
                    {revenueByMonth.every((b) => b.revenue === 0) ? (
                      <p className="flex h-full items-center justify-center text-sm text-muted-foreground print:text-xs">
                        {t("backoffice.reportsPage.noPaymentsPeriod")}
                      </p>
                    ) : (
                      <ResponsiveContainer width="100%" height="100%">
                        <BarChart data={revenueByMonth} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                          <CartesianGrid strokeDasharray="3 3" className="stroke-muted" />
                          <XAxis dataKey="month" tick={{ fontSize: 12 }} />
                          <YAxis
                            tick={{ fontSize: 12 }}
                            tickFormatter={(v) => `${Number(v) / 1000}k`}
                          />
                          <Tooltip
                            formatter={(value: number) => [
                              `${value.toLocaleString(chartLocale)} €`,
                              tooltipRevenueLabel,
                            ]}
                            contentStyle={{ borderRadius: 8 }}
                          />
                          <Bar
                            dataKey="revenue"
                            fill="hsl(215, 90%, 42%)"
                            radius={[4, 4, 0, 0]}
                            name={tooltipRevenueLabel}
                          />
                        </BarChart>
                      </ResponsiveContainer>
                    )}
                  </div>
                </div>

                <div className="rounded-xl border border-border bg-card p-6 shadow-card lg:col-span-2 print:col-span-1 print:break-inside-avoid print:p-3 print:shadow-none">
                  <h2 className="font-display text-base font-semibold text-foreground print:text-sm">
                    {t("backoffice.reportsPage.chartServicesTitle")}
                  </h2>
                  <p className="text-sm text-muted-foreground print:text-xs">
                    {t("backoffice.reportsPage.chartServicesSubtitle")}
                  </p>
                  <div className="mt-4 h-64 w-full print:mt-3 print:h-52 print:break-inside-avoid">
                    {popularServices.length === 0 ? (
                      <p className="flex h-full items-center justify-center text-sm text-muted-foreground print:text-xs">
                        {t("backoffice.reportsPage.noOrderLines")}
                      </p>
                    ) : (
                      <ResponsiveContainer width="100%" height="100%">
                        <PieChart>
                          <Pie
                            data={popularServices}
                            dataKey="value"
                            nameKey="name"
                            cx="50%"
                            cy="50%"
                            innerRadius={50}
                            outerRadius={80}
                            paddingAngle={2}
                          >
                            {popularServices.map((entry) => (
                              <Cell key={entry.rawName} fill={entry.color} />
                            ))}
                          </Pie>
                          <Tooltip formatter={(value: number) => [`${value} %`, tooltipShareLabel]} />
                          <Legend wrapperStyle={{ fontSize: 12 }} />
                        </PieChart>
                      </ResponsiveContainer>
                    )}
                  </div>
                </div>
              </div>

              <div className="hidden space-y-4 print:block print:break-inside-avoid">
                <div className="print:break-inside-avoid">
                  <h3 className="mb-2 font-display text-sm font-semibold">
                    {t("backoffice.reportsPage.sectionRevenue")}
                  </h3>
                  <div className="overflow-hidden rounded-md border border-border print:break-inside-avoid">
                    <table className="w-full border-collapse text-xs">
                      <thead className="print:break-inside-avoid">
                        <tr className="bg-muted/40 print:break-inside-avoid">
                          <th className="border-b border-border px-2 py-1 text-left font-medium">
                            {t("backoffice.reportsPage.colMonth")}
                          </th>
                          <th className="border-b border-border px-2 py-1 text-right font-medium">
                            {t("backoffice.reportsPage.colRevenue")}
                          </th>
                        </tr>
                      </thead>
                      <tbody>
                        {revenueByMonth.map((row) => (
                          <tr key={row.key} className="border-b border-border/60 print:break-inside-avoid">
                            <td className="px-2 py-1">{row.month}</td>
                            <td className="px-2 py-1 text-right">
                              {row.revenue.toLocaleString(chartLocale, {
                                minimumFractionDigits: 2,
                                maximumFractionDigits: 2,
                              })}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
                <div className="print:break-inside-avoid">
                  <h3 className="mb-2 font-display text-sm font-semibold">
                    {t("backoffice.reportsPage.sectionServices")}
                  </h3>
                  {popularServices.length === 0 ? (
                    <p className="text-xs text-muted-foreground">{t("backoffice.reportsPage.noOrderLines")}</p>
                  ) : (
                    <div className="overflow-hidden rounded-md border border-border print:break-inside-avoid">
                      <table className="w-full border-collapse text-xs">
                        <thead>
                          <tr className="bg-muted/40 print:break-inside-avoid">
                            <th className="border-b border-border px-2 py-1 text-left font-medium">
                              {t("backoffice.reportsPage.colService")}
                            </th>
                            <th className="border-b border-border px-2 py-1 text-right font-medium">
                              {t("backoffice.reportsPage.colShare")}
                            </th>
                          </tr>
                        </thead>
                        <tbody>
                          {popularServices.map((row) => (
                            <tr key={row.rawName} className="border-b border-border/60 print:break-inside-avoid">
                              <td className="px-2 py-1">{row.name}</td>
                              <td className="px-2 py-1 text-right">{row.value}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>
              </div>
            </div>
          </DataFetchState>
        </div>

        <div className="absolute right-0 top-0 z-10 flex flex-wrap justify-end gap-2 print:hidden">
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={exportDisabled}
            onClick={handleExportCSV}
            className="gap-2"
          >
            <Download className="h-4 w-4 shrink-0" aria-hidden />
            {t("backoffice.reportsPage.exportCsv")}
          </Button>
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={exportDisabled}
            onClick={handleExportPDF}
            className="gap-2"
          >
            <FileText className="h-4 w-4 shrink-0" aria-hidden />
            {t("backoffice.reportsPage.exportPdf")}
          </Button>
        </div>
      </div>
    </BackOfficeLayout>
  );
}
