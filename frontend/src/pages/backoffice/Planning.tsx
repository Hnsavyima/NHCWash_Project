import { useEffect, useMemo, useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { CalendarClock, Package, Truck } from "lucide-react";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import { RescheduleAppointmentModal } from "@/components/backoffice/RescheduleAppointmentModal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from "@/components/ui/tooltip";
import { useAuth } from "@/auth/AuthContext";
import { ApiError } from "@/lib/api";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";
import { getStaffPlanningAppointments, type StaffPlanningAppointmentDto } from "@/services/staffPlanning";
import { toast } from "@/components/ui/sonner";
import { Pagination } from "@/components/ui/pagination";

/** Abréviations des jours, lundi en tête, dans la langue affichée (le 1er janvier 2024 est un lundi). */
function weekdayShortLabels(locale: string): string[] {
  const fmt = new Intl.DateTimeFormat(locale, { weekday: "short", timeZone: "UTC" });
  return Array.from({ length: 7 }, (_, i) => fmt.format(new Date(Date.UTC(2024, 0, 1 + i))));
}

/** Monday = 0 … Sunday = 6 */
function mondayFirstIndex(iso: string | null | undefined): number | null {
  if (!iso) return null;
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return null;
  const js = d.getDay();
  return js === 0 ? 6 : js - 1;
}

function formatTimeRange(start: string | null, end: string | null, locale: string): string {
  if (!start || !end) return "—";
  const a = new Date(start);
  const b = new Date(end);
  if (Number.isNaN(a.getTime()) || Number.isNaN(b.getTime())) return "—";
  const tf = new Intl.DateTimeFormat(locale, { hour: "2-digit", minute: "2-digit" });
  return `${tf.format(a)}–${tf.format(b)}`;
}

function formatDayTitle(iso: string | null, locale: string): string {
  if (!iso) return "";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return "";
  return d.toLocaleDateString(locale, { weekday: "long", day: "numeric", month: "long" });
}

function isPickupAppointment(s: StaffPlanningAppointmentDto): boolean {
  return s.appointmentType === "PICKUP" || s.slotType === "PICKUP";
}

/** One-line label for the card: client name, else first segment of address (e.g. city). */
function calendarClientLine(s: StaffPlanningAppointmentDto): string {
  const name = s.clientName?.trim();
  if (name) return name;
  const addr = s.addressSummary?.trim();
  if (!addr) return "—";
  const first = addr.split(",")[0]?.trim();
  return first || addr;
}

export default function Planning() {
  const { t, i18n } = useTranslation();
  const { user: planningUser } = useAuth();
  const dateLocale = dateLocaleFromI18n(i18n.language);
  const queryClient = useQueryClient();
  const [rescheduleOpen, setRescheduleOpen] = useState(false);
  const [rescheduleAppointment, setRescheduleAppointment] = useState<StaffPlanningAppointmentDto | null>(null);
  const [listPage, setListPage] = useState(1);

  const {
    data: rows = [],
    isPending: loading,
    isError,
    error: queryError,
  } = useQuery({
    queryKey: ["planning", "staff-appointments"],
    queryFn: getStaffPlanningAppointments,
  });

  const error =
    isError && queryError
      ? queryError instanceof ApiError
        ? queryError.message
        : queryError instanceof Error
          ? queryError.message
          : t("backoffice.planningPage.loadError")
      : null;

  const dayLabels = useMemo(() => weekdayShortLabels(dateLocale), [dateLocale]);

  const byDayIndex = useMemo(() => {
    const map: StaffPlanningAppointmentDto[][] = [[], [], [], [], [], [], []];
    for (const r of rows) {
      const idx = mondayFirstIndex(r.slotStartAt);
      if (idx == null) continue;
      map[idx].push(r);
    }
    for (const list of map) {
      list.sort((a, b) => String(a.slotStartAt).localeCompare(String(b.slotStartAt)));
    }
    return map;
  }, [rows]);

  // Liste paginée uniquement : les rendez-vous les plus récents d'abord, sinon un rendez-vous qui
  // vient d'être pris n'apparaît qu'en dernière page. Une COPIE est inversée à dessein — `rows` reste
  // dans l'ordre chronologique croissant renvoyé par le serveur, dont dépend la grille hebdomadaire
  // ci-dessus (byDayIndex). Inverser en place, ou inverser l'ORDER BY du repository, retournerait
  // aussi la grille.
  const sourceData = useMemo(() => [...rows].reverse(), [rows]);

  useEffect(() => {
    setListPage(1);
  }, [rows.length]);

  const ITEMS_PER_PAGE = 10;
  const totalPages = Math.ceil(sourceData.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(listPage, totalPages || 1));
  const paginatedData = sourceData.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  const openReschedule = (a: StaffPlanningAppointmentDto) => {
    setRescheduleAppointment(a);
    setRescheduleOpen(true);
  };

  const handleRescheduleSuccess = () => {
    toast.success(t("toast.appointmentRescheduled"));
    void queryClient.invalidateQueries({ queryKey: ["planning"] });
  };

  return (
    <BackOfficeLayout>
      <TooltipProvider delayDuration={200}>
        <div className="space-y-4">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="font-display text-2xl font-bold text-foreground">{t("backoffice.wip.planning.title")}</h1>
              {planningUser?.subRole && (
                <Badge variant="outline">
                  {t(`backoffice.userManagement.subRole_${planningUser.subRole}`, { defaultValue: planningUser.subRole })}
                </Badge>
              )}
            </div>
            <p className="text-sm text-muted-foreground">{t("backoffice.planningPage.subtitle")}</p>
          </div>

          <DataFetchState
            loading={loading}
            error={error}
            empty={!loading && !error && rows.length === 0}
            emptyMessage={t("backoffice.ordersManagement.noOrders")}
          >
            <Tabs defaultValue="calendar" className="w-full">
              <TabsList className="grid w-full max-w-md grid-cols-2 sm:inline-flex">
                <TabsTrigger value="calendar">{t("backoffice.planningPage.viewCalendar")}</TabsTrigger>
                <TabsTrigger value="list">{t("backoffice.planningPage.viewList")}</TabsTrigger>
              </TabsList>

              <TabsContent value="calendar" className="mt-4 focus-visible:outline-none">
                <div className="max-h-[65vh] overflow-y-auto custom-scrollbar relative rounded-lg border border-border bg-muted/20">
                  <div className="grid grid-cols-1 gap-1 p-1 sm:grid-cols-2 lg:grid-cols-7 lg:gap-2">
                    {dayLabels.map((label, idx) => {
                      const slots = byDayIndex[idx] ?? [];
                      return (
                        <div
                          key={label}
                          className="flex min-h-[120px] flex-col rounded-md border border-border bg-card"
                        >
                          <div className="sticky top-0 z-10 border-b border-border bg-card px-1 py-1.5 text-center shadow-sm">
                            <p className="font-display text-xs font-bold text-foreground">{label}</p>
                          </div>
                          <div className="flex flex-1 flex-col gap-2 p-2">
                            {slots.length === 0 ? (
                              <div className="min-h-[72px] flex-1 rounded border border-dashed border-border/80 bg-muted/10" />
                            ) : (
                              slots.map((s) => {
                                const isPickup = isPickupAppointment(s);
                                const clientLine = calendarClientLine(s);
                                const tipTitle = s.clientName?.trim() || "—";
                                const tipAddr = s.addressSummary?.trim() || "—";
                                return (
                                  <div
                                    key={s.id}
                                    role="button"
                                    tabIndex={0}
                                    onClick={() => openReschedule(s)}
                                    onKeyDown={(e) => {
                                      if (e.key === "Enter" || e.key === " ") {
                                        e.preventDefault();
                                        openReschedule(s);
                                      }
                                    }}
                                    className={`flex cursor-pointer flex-col gap-1.5 rounded-lg border border-gray-100 p-3 shadow-sm transition-shadow hover:shadow-md dark:border-gray-800 ${
                                      isPickup
                                        ? "bg-blue-50 dark:bg-blue-950/30"
                                        : "bg-emerald-50 dark:bg-emerald-950/30"
                                    }`}
                                  >
                                    <div className="flex items-center justify-between gap-2">
                                      <span className="min-w-0 text-sm font-semibold leading-snug text-gray-800 dark:text-gray-100">
                                        {formatTimeRange(s.slotStartAt, s.slotEndAt, dateLocale)}
                                      </span>
                                      <div className="flex shrink-0 items-center gap-0.5" onClick={(e) => e.stopPropagation()}>
                                        {isPickup ? (
                                          <Package
                                            className="h-4 w-4 shrink-0 text-blue-600 dark:text-blue-400"
                                            aria-hidden
                                          />
                                        ) : (
                                          <Truck
                                            className="h-4 w-4 shrink-0 text-emerald-600 dark:text-emerald-400"
                                            aria-hidden
                                          />
                                        )}
                                        <Button
                                          type="button"
                                          variant="ghost"
                                          size="icon"
                                          className="h-7 w-7 text-gray-600 hover:text-gray-900 dark:text-gray-300 dark:hover:text-gray-50"
                                          title={t("backoffice.rescheduleModal.reschedule")}
                                          onClick={(e) => {
                                            e.stopPropagation();
                                            openReschedule(s);
                                          }}
                                        >
                                          <CalendarClock className="h-3.5 w-3.5" />
                                        </Button>
                                      </div>
                                    </div>
                                    <p className="font-mono text-xs font-medium text-gray-500 dark:text-gray-400">
                                      CMD-{String(s.orderId).padStart(3, "0")}
                                    </p>
                                    <Tooltip>
                                      <TooltipTrigger asChild>
                                        <span className="block w-full cursor-default truncate text-xs text-gray-600 dark:text-gray-300">
                                          {clientLine}
                                        </span>
                                      </TooltipTrigger>
                                      <TooltipContent side="bottom" className="max-w-[280px] text-xs">
                                        <p className="font-medium text-foreground">{tipTitle}</p>
                                        <p className="mt-1 text-muted-foreground">{tipAddr}</p>
                                      </TooltipContent>
                                    </Tooltip>
                                  </div>
                                );
                              })
                            )}
                          </div>
                        </div>
                      );
                    })}
                  </div>
                </div>
              </TabsContent>

              <TabsContent value="list" className="mt-4 focus-visible:outline-none">
                <div className="rounded-xl border border-border bg-card p-4 shadow-card">
                  <h2 className="font-display text-base font-semibold text-foreground">{t("backoffice.planningPage.listTitle")}</h2>
                  <p className="mt-1 text-sm text-muted-foreground">{t("backoffice.planningPage.listSubtitle")}</p>
                  <div className="mt-3 max-h-[70vh] overflow-y-auto custom-scrollbar overflow-x-auto rounded-md border border-border">
                    <table className="w-full min-w-[800px] text-left text-sm">
                      <thead className="sticky top-0 z-10 border-b border-border bg-card shadow-sm">
                        <tr className="text-xs font-medium uppercase tracking-wider text-muted-foreground">
                          <th className="py-2 pl-3 pr-4">{t("backoffice.timeSlots.recurring.colDay")}</th>
                          <th className="py-2 pr-4">{t("backoffice.rescheduleModal.slotLabel")}</th>
                          <th className="py-2 pr-4">{t("backoffice.timeSlots.colType")}</th>
                          <th className="py-2 pr-4">{t("backoffice.ordersManagement.command")}</th>
                          <th className="py-2 pr-4">{t("backoffice.client")}</th>
                          <th className="py-2 pr-4">{t("backoffice.customerDirectory.colAddress")}</th>
                          <th className="py-2 pr-3 text-right">{t("backoffice.actions")}</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-border">
                        {paginatedData.map((s) => {
                          const isPickup = isPickupAppointment(s);
                          return (
                            <tr key={s.id} className="hover:bg-muted/30">
                              <td className="py-3 pl-3 pr-4 capitalize text-muted-foreground">
                                {formatDayTitle(s.slotStartAt, dateLocale)}
                              </td>
                              <td className="py-3 pr-4 font-medium">{formatTimeRange(s.slotStartAt, s.slotEndAt, dateLocale)}</td>
                              <td className="py-3 pr-4">
                                {isPickup ? (
                                  <Badge className="border-blue-200 bg-blue-100 text-blue-900 hover:bg-blue-100">
                                    {t("newOrder.pickup")}
                                  </Badge>
                                ) : (
                                  <Badge className="border-emerald-200 bg-emerald-100 text-emerald-900 hover:bg-emerald-100">
                                    {t("newOrder.delivery")}
                                  </Badge>
                                )}
                              </td>
                              <td className="py-3 pr-4 font-mono text-xs">CMD-{String(s.orderId).padStart(3, "0")}</td>
                              <td className="py-3 pr-4">{s.clientName ?? "—"}</td>
                              <td className="py-3 pr-4 text-muted-foreground">
                                {s.fulfillmentMode === "IN_STORE"
                                  ? t("fulfillment.storeShort")
                                  : s.addressSummary ?? "—"}
                              </td>
                              <td className="py-3 pr-3 text-right">
                                <Button
                                  type="button"
                                  variant="outline"
                                  size="sm"
                                  className="gap-1.5"
                                  onClick={() => openReschedule(s)}
                                >
                                  <CalendarClock className="h-4 w-4" />
                                  {t("backoffice.rescheduleModal.reschedule")}
                                </Button>
                              </td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>
                  {totalPages > 1 ? (
                    <div className="mt-4 border-t border-gray-100 px-4 pt-4 pb-2 dark:border-gray-800">
                      <Pagination
                        className="border-t-0 bg-transparent"
                        currentPage={page}
                        totalPages={totalPages}
                        onPageChange={setListPage}
                      />
                    </div>
                  ) : null}
                </div>
              </TabsContent>
            </Tabs>
          </DataFetchState>

          <RescheduleAppointmentModal
            appointment={rescheduleAppointment}
            open={rescheduleOpen}
            onOpenChange={(o) => {
              setRescheduleOpen(o);
              if (!o) setRescheduleAppointment(null);
            }}
            onSuccess={handleRescheduleSuccess}
          />
        </div>
      </TooltipProvider>
    </BackOfficeLayout>
  );
}
