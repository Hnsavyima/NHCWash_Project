import { useMemo } from "react";
import { Link } from "react-router-dom";
import { PlusCircle, Package, Clock, CheckCircle, ArrowRight, CalendarClock, type LucideIcon } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useTranslation } from "react-i18next";
import ClientLayout from "@/components/layouts/ClientLayout";
import { useQuery } from "@tanstack/react-query";
import { getOrders } from "@/services/orders";
import { getMyAppointments } from "@/services/appointments";
import { getTimeSlots } from "@/services/timeslots";
import { orderDisplayTotal, orderServiceSummary, statusBadgeClass } from "@/types";
import { isDeliveredInMonth } from "@/utils/orderMetrics";
import {
  isOrderActiveClient,
  isOrderPendingClient,
  normalizeOrderStatus,
} from "@/utils/orderStatus";
import { useAuth } from "@/auth/AuthContext";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";

const ClientDashboard = () => {
  const { t, i18n } = useTranslation();
  const lang = (i18n.language || "fr").slice(0, 2);
  const { user } = useAuth();
  const { data: orders = [], isLoading, error } = useQuery({
    queryKey: ["orders", lang],
    queryFn: () => getOrders(lang),
    refetchOnWindowFocus: true,
  });

  // Prochaine collecte : aucun endpoint ne renvoie la date d'un rendez-vous (AppointmentDTO ne porte
  // que timeSlotId). On joint donc les deux listes déjà exposées — rendez-vous du client et créneaux
  // actifs — plutôt que d'ajouter une route au backend.
  const { data: appointments = [] } = useQuery({
    queryKey: ["appointments", "me"],
    queryFn: getMyAppointments,
    refetchOnWindowFocus: true,
  });
  const { data: pickupSlots = [] } = useQuery({
    queryKey: ["timeslots", "PICKUP"],
    queryFn: () => getTimeSlots("PICKUP"),
  });

  const { activeCount, pendingCount, deliveredMonthCount } = useMemo(() => {
    const activeCount = orders.filter((o) => isOrderActiveClient(o.status)).length;
    const pendingCount = orders.filter((o) => isOrderPendingClient(o.status)).length;
    // « Livrées ce mois » = livraisons SURVENUES ce mois-ci. Le prédicat s'appuie sur la transition
    // vers DELIVERED enregistrée dans le journal de statuts. L'ancienne version comptait
    // (DELIVERED OU PAID) à la date de CRÉATION : une commande payée à l'instant s'y ajoutait
    // immédiatement, sans qu'aucune livraison ait eu lieu.
    const deliveredMonthCount = orders.filter((o) => isDeliveredInMonth(o)).length;
    return { activeCount, pendingCount, deliveredMonthCount };
  }, [orders]);

  /** Prochain rendez-vous de collecte à venir, ou null. Les rendez-vous annulés sont déjà exclus par l'API. */
  const nextPickup = useMemo(() => {
    const slotById = new Map(pickupSlots.map((s) => [s.id, s]));
    const now = Date.now();
    return appointments
      .filter((a) => a.appointmentType === "PICKUP")
      .map((a) => ({ appointment: a, slot: slotById.get(a.timeSlotId) }))
      .filter((r) => r.slot != null && new Date(r.slot.startAt).getTime() > now)
      .sort((a, b) => new Date(a.slot!.startAt).getTime() - new Date(b.slot!.startAt).getTime())[0] ?? null;
  }, [appointments, pickupSlots]);

  const dateLocale = dateLocaleFromI18n(i18n.language);
  const formatSlotDay = (iso: string) =>
    new Date(iso).toLocaleDateString(dateLocale, { weekday: "short", day: "numeric", month: "short" });
  const formatSlotTime = (iso: string) =>
    new Date(iso).toLocaleTimeString(dateLocale, { hour: "2-digit", minute: "2-digit", hour12: false });

  const stats: {
    label: string;
    value: string;
    sub?: string;
    icon: LucideIcon;
    color: string;
    to?: string;
  }[] = [
    {
      label: t("dashboard.activeOrders"),
      value: String(activeCount),
      icon: Package,
      color: "text-primary",
      to: "/dashboard/orders?filter=active",
    },
    {
      label: t("dashboard.pending"),
      value: String(pendingCount),
      icon: Clock,
      color: "text-warning",
      to: "/dashboard/orders?filter=pending",
    },
    {
      label: t("dashboard.deliveredMonth"),
      value: String(deliveredMonthCount),
      icon: CheckCircle,
      color: "text-success",
      to: "/dashboard/orders?filter=delivered-month",
    },
    {
      label: t("dashboard.nextPickup"),
      value: nextPickup ? formatSlotDay(nextPickup.slot!.startAt) : "—",
      sub: nextPickup
        ? `${formatSlotTime(nextPickup.slot!.startAt)} – ${formatSlotTime(nextPickup.slot!.endAt)}`
        : t("dashboard.noPickupPlanned"),
      icon: CalendarClock,
      color: "text-primary",
      to: nextPickup ? `/dashboard/orders/${nextPickup.appointment.orderId}` : undefined,
    },
  ];

  const formatDate = (iso: string | null) =>
    iso
      ? new Date(iso).toLocaleDateString(dateLocaleFromI18n(i18n.language), {
          day: "numeric",
          month: "short",
          year: "numeric",
        })
      : "—";

  const firstName = user?.firstName ?? "";

  return (
    <ClientLayout>
      <div className="space-y-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h1 className="font-display text-2xl font-bold text-foreground">
              {t("dashboard.greeting", { name: firstName })}
            </h1>
            <p className="text-sm text-muted-foreground">{t("dashboard.summary")}</p>
          </div>
          <Link to="/dashboard/new-order">
            <Button className="gap-2 gradient-hero border-0 text-primary-foreground hover:opacity-90">
              <PlusCircle className="h-4 w-4" /> {t("dashboard.newOrder")}
            </Button>
          </Link>
        </div>

        {error && (
          <p className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-sm text-destructive">
            {(error as Error).message}
          </p>
        )}

        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {stats.map((stat) => {
            const cardClass = "rounded-xl border border-border bg-card p-5 shadow-card";
            const content = (
              <>
                <div className="flex items-center justify-between">
                  <span className="text-sm text-muted-foreground">{stat.label}</span>
                  <stat.icon className={`h-5 w-5 ${stat.color}`} />
                </div>
                <p className="mt-2 font-display text-2xl font-bold text-foreground">{stat.value}</p>
                {stat.sub && <p className="mt-1 text-xs text-muted-foreground">{stat.sub}</p>}
              </>
            );
            // Un <Link> donne nativement le focus clavier et l'activation par Entrée : pas de
            // role/tabIndex/onKeyDown à réimplémenter. Sans `to`, la carte reste un simple bloc
            // (ni curseur main, ni focus).
            return stat.to ? (
              <Link
                key={stat.label}
                to={stat.to}
                className={`${cardClass} block transition-colors hover:bg-muted/50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2`}
              >
                {content}
              </Link>
            ) : (
              <div key={stat.label} className={cardClass}>
                {content}
              </div>
            );
          })}
        </div>

        <div className="rounded-xl border border-border bg-card shadow-card">
          <div className="flex items-center justify-between border-b border-border px-6 py-4">
            <h3 className="font-display text-base font-semibold text-foreground">{t("dashboard.recentOrders")}</h3>
            <Link to="/dashboard/orders" className="flex items-center gap-1 text-sm text-primary hover:underline">
              {t("dashboard.viewAll")} <ArrowRight className="h-3 w-3" />
            </Link>
          </div>
          <div className="divide-y divide-border">
            {isLoading && (
              <div className="px-6 py-8 text-center text-sm text-muted-foreground">…</div>
            )}
            {!isLoading &&
              orders.slice(0, 4).map((order) => {
                const badgeClass = statusBadgeClass(order.status);
                return (
                  <Link
                    key={order.id}
                    to={`/dashboard/orders/${order.id}`}
                    className="flex items-center justify-between gap-4 px-6 py-4 transition-colors hover:bg-muted/50"
                  >
                    <div className="flex min-w-0 items-center gap-4">
                      <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-primary/5">
                        <Package className="h-5 w-5 text-primary" />
                      </div>
                      <div className="min-w-0">
                        <p className="text-sm font-medium text-foreground">CMD-{String(order.id).padStart(3, "0")}</p>
                        {/* La liste des services est tronquée, la date ne l'est jamais : une commande à dix
                            services ne doit pas repousser le badge et le montant hors de la ligne. */}
                        <p className="flex min-w-0 items-baseline gap-1 text-xs text-muted-foreground">
                          <span className="min-w-0 truncate">{orderServiceSummary(order)}</span>
                          <span className="shrink-0">• {formatDate(order.createdAt)}</span>
                        </p>
                      </div>
                    </div>
                    <div className="flex shrink-0 items-center gap-4">
                      <span className={`whitespace-nowrap rounded-full px-3 py-1 text-xs font-medium ${badgeClass}`}>
                        {t(`status.${order.status}`, { defaultValue: order.status })}
                      </span>
                      <span className="text-sm font-semibold text-foreground">
                        {orderDisplayTotal(order).toFixed(2)}€
                      </span>
                    </div>
                  </Link>
                );
              })}
            {!isLoading && orders.length === 0 && (
              <div className="px-6 py-8 text-center text-sm text-muted-foreground">{t("orders.noOrders")}</div>
            )}
          </div>
        </div>
      </div>
    </ClientLayout>
  );
};

export default ClientDashboard;
