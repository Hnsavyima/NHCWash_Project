import { useState, useEffect, useMemo, useCallback, useRef } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import {
  Check,
  ArrowLeft,
  ArrowRight,
  CreditCard,
  Plus,
  Home,
  Banknote,
  CheckCircle2,
  Info,
} from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { Checkbox } from "@/components/ui/checkbox";
import { RadioGroup, RadioGroupItem } from "@/components/ui/radio-group";
import { usePublicGlobalSettings } from "@/hooks/usePublicGlobalSettings";
import { siteLegalInterpolation } from "@/lib/siteLegalInterpolation";
import { SlotPickerList, isSlotFull } from "@/components/order/SlotPickerList";
import { useTranslation } from "react-i18next";
import ClientLayout from "@/components/layouts/ClientLayout";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { getServices } from "@/services/services";
import { getAddresses, createAddress } from "@/services/addresses";
import { getTimeSlots } from "@/services/timeslots";
import { createOrder } from "@/services/orders";
import { createCheckoutSession } from "@/services/payments";
import { bookAppointment } from "@/services/appointments";
import { serviceUnitPrice, formatAddressLine, type CheckoutPaymentMode, type FulfillmentMode } from "@/types";
import {
  serviceUnit,
  priceUnitSuffix,
  minQuantityLabel,
  effectiveMinQuantity,
  quantityUnitSuffix,
  serviceDelayLabel,
} from "@/lib/pricingUnit";
import { computeOrderEconomics } from "@/lib/orderEconomics";
import { ApiError } from "@/lib/api";
import { toast } from "@/components/ui/sonner";
import type { TimeSlotDto } from "@/types";
import {
  EXPRESS_SYSTEM_CODE,
  computeTurnaroundHours,
  formatDayKeyLong,
  formatSlotTimeRange,
  generateMockTimeSlots,
  groupSlotsByCalendarDay,
  isDeliveryValidForPickup,
  toLocalDateKey,
} from "@/utils/mockTimeSlots";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";
import { SlotCalendar } from "@/components/order/SlotCalendar";
import { serviceIcon } from "@/lib/serviceIcon";

function orderFlowLocale(lang: string): string {
  return dateLocaleFromI18n(lang);
}

function filterUpcomingSlots(slots: TimeSlotDto[]): TimeSlotDto[] {
  const now = Date.now();
  return slots.filter((s) => new Date(s.endAt).getTime() > now);
}

async function loadTimeSlotsWithFallback(type: "PICKUP" | "DELIVERY"): Promise<TimeSlotDto[]> {
  const rows = await getTimeSlots(type);
  // Do not fallback to mock slots for checkout: mock IDs don't exist in DB,
  // which would make appointment booking fail with "Créneau introuvable".
  return filterUpcomingSlots(rows);
}

const NewOrderPage = () => {
  const { t, i18n } = useTranslation();
  const [searchParams, setSearchParams] = useSearchParams();
  const navigate = useNavigate();
  const qc = useQueryClient();
  const lang = (i18n.language || "fr").slice(0, 2);

  // Step is URL-driven (?step=N) so each step is a browser-history entry: the browser Back button
  // (and the in-form "Retour") step back one screen instead of leaving the route. The component
  // stays mounted across step changes, so all wizard state below is preserved automatically.
  const step = Math.min(4, Math.max(0, Number.parseInt(searchParams.get("step") ?? "0", 10) || 0));
  const setStep = useCallback((nextOrFn: number | ((s: number) => number)) => {
    // Functional updater reads the CURRENT params (robust even if this closure is stale, e.g. when
    // called from the memoized resetOrderWizard). Pushing a new ?step is a history entry.
    setSearchParams((prev) => {
      const cur = Math.min(4, Math.max(0, Number.parseInt(prev.get("step") ?? "0", 10) || 0));
      const next = typeof nextOrFn === "function" ? nextOrFn(cur) : nextOrFn;
      const p = new URLSearchParams(prev);
      p.set("step", String(Math.min(4, Math.max(0, next))));
      return p;
    });
  }, [setSearchParams]);
  const [selectedItems, setSelectedItems] = useState<Record<number, number>>({});
  const [instructions, setInstructions] = useState("");
  const [selectedAddressId, setSelectedAddressId] = useState<number | null>(null);
  const [showNewAddress, setShowNewAddress] = useState(false);
  const [newAddress, setNewAddress] = useState({ street: "", city: "", postalCode: "", country: "Belgium" });
  const [addrError, setAddrError] = useState<string | null>(null);
  const [selectedPickupSlot, setSelectedPickupSlot] = useState<number | null>(null);
  const [selectedDeliverySlot, setSelectedDeliverySlot] = useState<number | null>(null);
  // Which calendar day is open (whose slots are shown). UI-only; the submitted payload
  // still keys off selectedPickupSlot/selectedDeliverySlot (slot ids).
  const [pickupDayKey, setPickupDayKey] = useState<string | null>(null);
  const [deliveryDayKey, setDeliveryDayKey] = useState<string | null>(null);
  const [paying, setPaying] = useState(false);
  // Verrou SYNCHRONE du double-envoi. `paying` est un état React : entre deux clics rapides, le re-rendu
  // qui désactive le bouton peut ne pas avoir eu lieu, et le second clic passerait. Une ref est mise à
  // jour immédiatement, donc elle bloque dès le même tick.
  const submittingRef = useRef(false);
  // Commande déjà créée par une tentative précédente qui a échoué APRÈS sa création (réservation de
  // créneau en erreur, initialisation du paiement en erreur). La conserver permet de reprendre là où l'on
  // s'est arrêté au lieu de recréer une commande — c'est ce qui produisait deux commandes identiques.
  const [createdOrderId, setCreatedOrderId] = useState<number | null>(null);
  const [pickupBooked, setPickupBooked] = useState(false);
  const [deliveryBooked, setDeliveryBooked] = useState(false);
  const [checkoutMode, setCheckoutMode] = useState<CheckoutPaymentMode>("ONLINE");
  const [fulfillmentMode, setFulfillmentMode] = useState<FulfillmentMode>("HOME_DELIVERY");
  const [immediateConsent, setImmediateConsent] = useState(false);
  const [onSiteSuccess, setOnSiteSuccess] = useState(false);
  // Calm, transient notice shown on the Express card after it is auto-deselected (not an error toast).
  const [expressRemovedNotice, setExpressRemovedNotice] = useState(false);
  const { data: site } = usePublicGlobalSettings();
  const legalVars = siteLegalInterpolation(site);
  const isInStore = fulfillmentMode === "IN_STORE";

  /** Oublie la commande en cours de reprise : la prochaine validation en créera une nouvelle. */
  const clearPendingOrder = useCallback(() => {
    setCreatedOrderId(null);
    setPickupBooked(false);
    setDeliveryBooked(false);
  }, []);

  const resetOrderWizard = useCallback(() => {
    setOnSiteSuccess(false);
    setExpressRemovedNotice(false);
    setStep(0);
    setSelectedItems({});
    setInstructions("");
    setSelectedPickupSlot(null);
    setSelectedDeliverySlot(null);
    setPickupDayKey(null);
    setDeliveryDayKey(null);
    setCheckoutMode("ONLINE");
    setFulfillmentMode("HOME_DELIVERY");
    setImmediateConsent(false);
    clearPendingOrder();
  }, [setStep, clearPendingOrder]);

  const { data: services = [], isLoading: loadingSvc } = useQuery({
    queryKey: ["services", lang],
    queryFn: () => getServices(lang),
  });

  useEffect(() => {
    const raw = searchParams.get("preselect") ?? searchParams.get("service");
    if (raw == null) return;
    if (loadingSvc) return;
    const id = Number.parseInt(raw, 10);
    const next = new URLSearchParams(searchParams);
    next.delete("preselect");
    next.delete("service");
    if (!Number.isFinite(id) || id < 1) {
      setSearchParams(next, { replace: true });
      return;
    }
    const preselectSvc = services.find((s) => s.id === id);
    if (preselectSvc) {
      setSelectedItems((prev) => (prev[id] ? prev : { ...prev, [id]: effectiveMinQuantity(preselectSvc) }));
    }
    setSearchParams(next, { replace: true });
  }, [loadingSvc, services, searchParams, setSearchParams]);

  const { data: addresses = [], isLoading: loadingAddr } = useQuery({
    queryKey: ["addresses"],
    queryFn: getAddresses,
  });

  const { data: pickupSlots = [], isLoading: loadingPickup } = useQuery({
    queryKey: ["timeslots", "PICKUP"],
    queryFn: () => loadTimeSlotsWithFallback("PICKUP"),
  });

  const { data: deliverySlots = [], isLoading: loadingDelivery } = useQuery({
    queryKey: ["timeslots", "DELIVERY"],
    queryFn: () => loadTimeSlotsWithFallback("DELIVERY"),
  });

  const slotLocale = orderFlowLocale(lang);

  const pickupDayGroups = useMemo(
    () => groupSlotsByCalendarDay(pickupSlots, slotLocale),
    [pickupSlots, slotLocale]
  );

  const deliveryDayGroups = useMemo(
    () => groupSlotsByCalendarDay(deliverySlots, slotLocale),
    [deliverySlots, slotLocale]
  );

  const selectedPickup = useMemo(
    () => pickupSlots.find((s) => s.id === selectedPickupSlot) ?? null,
    [pickupSlots, selectedPickupSlot]
  );

  const selectedDelivery = useMemo(
    () => deliverySlots.find((s) => s.id === selectedDeliverySlot) ?? null,
    [deliverySlots, selectedDeliverySlot]
  );

  // Day → slots maps and enabled-day sets, derived from the already-fetched slots (no new API calls).
  const pickupDayMap = useMemo(
    () => new Map(pickupDayGroups.map((g) => [g.dateKey, g.slots])),
    [pickupDayGroups]
  );
  const pickupEnabledDays = useMemo(
    () => new Set(pickupDayGroups.map((g) => g.dateKey)),
    [pickupDayGroups]
  );

  const deliveryDayMap = useMemo(
    () => new Map(deliveryDayGroups.map((g) => [g.dateKey, g.slots])),
    [deliveryDayGroups]
  );
  // Turnaround (mirrors backend TurnaroundCalculator): flat 48h, 24h iff the cart contains Express.
  // Drives every delivery-slot validation point below.
  const turnaroundHours = computeTurnaroundHours(
    Object.keys(selectedItems).map((id) => ({
      systemCode: services.find((s) => s.id === Number(id))?.systemCode ?? null,
    }))
  );

  // Express is an add-on: selectable only once a regular (non-Express) service is in the cart.
  const isExpressService = (svc?: { systemCode?: string | null }) => svc?.systemCode === EXPRESS_SYSTEM_CODE;
  const hasRegularSelected = Object.keys(selectedItems).some(
    (id) => !isExpressService(services.find((s) => s.id === Number(id)))
  );

  // A delivery day is selectable only if it has ≥1 slot satisfying the turnaround-after-pickup rule.
  const deliveryEnabledDays = useMemo(() => {
    const set = new Set<string>();
    if (!selectedPickup) return set;
    for (const g of deliveryDayGroups) {
      if (g.slots.some((slot) => isDeliveryValidForPickup(selectedPickup, slot, turnaroundHours))) set.add(g.dateKey);
    }
    return set;
  }, [deliveryDayGroups, selectedPickup, turnaroundHours]);

  // Active day = the day the user is browsing, else the day of the already-selected slot.
  const pickupActiveDay =
    pickupDayKey ?? (selectedPickup ? toLocalDateKey(new Date(selectedPickup.startAt)) : null);
  const deliveryActiveDay =
    deliveryDayKey ?? (selectedDelivery ? toLocalDateKey(new Date(selectedDelivery.startAt)) : null);

  const pickupDaySlots = pickupActiveDay ? pickupDayMap.get(pickupActiveDay) ?? [] : [];
  const deliveryDaySlots = deliveryActiveDay ? deliveryDayMap.get(deliveryActiveDay) ?? [] : [];

  const handlePickupDaySelect = (key: string) => {
    setPickupDayKey(key);
    // Selecting a different day invalidates a pickup slot chosen on another day (and its delivery).
    if (selectedPickup && toLocalDateKey(new Date(selectedPickup.startAt)) !== key) {
      setSelectedPickupSlot(null);
      setSelectedDeliverySlot(null);
      setDeliveryDayKey(null);
    }
  };

  const handlePickupSlotSelect = (slot: TimeSlotDto) => {
    setSelectedPickupSlot(slot.id);
    setSelectedDeliverySlot(null);
    setDeliveryDayKey(null);
  };

  const handleDeliveryDaySelect = (key: string) => {
    setDeliveryDayKey(key);
    if (selectedDelivery && toLocalDateKey(new Date(selectedDelivery.startAt)) !== key) {
      setSelectedDeliverySlot(null);
    }
  };

  // Turnaround can change while slots are already selected (user goes back and adds/removes a service).
  // Drop a now-invalid delivery slot and tell the user — never keep it silently.
  useEffect(() => {
    if (selectedPickupSlot == null || selectedDeliverySlot == null) return;
    const del = deliverySlots.find((s) => s.id === selectedDeliverySlot);
    const pu = pickupSlots.find((s) => s.id === selectedPickupSlot);
    if (pu && del && !isDeliveryValidForPickup(pu, del, turnaroundHours)) {
      setSelectedDeliverySlot(null);
      toast.error(t("newOrder.deliverySlotDropped", { hours: turnaroundHours }));
    }
  }, [selectedPickupSlot, selectedDeliverySlot, pickupSlots, deliverySlots, turnaroundHours, t]);

  // Express is an add-on: if the last regular service is removed while Express is selected, drop Express
  // and tell the user — never leave a silent Express-only cart.
  useEffect(() => {
    const ids = Object.keys(selectedItems);
    const hasExpress = ids.some((id) => services.find((s) => s.id === Number(id))?.systemCode === EXPRESS_SYSTEM_CODE);
    const hasRegular = ids.some((id) => {
      const svc = services.find((s) => s.id === Number(id));
      return svc != null && svc.systemCode !== EXPRESS_SYSTEM_CODE;
    });
    if (hasExpress && !hasRegular) {
      setSelectedItems((prev) => {
        const next = { ...prev };
        for (const key of Object.keys(next)) {
          if (services.find((s) => s.id === Number(key))?.systemCode === EXPRESS_SYSTEM_CODE) {
            delete next[Number(key)];
          }
        }
        return next;
      });
      setExpressRemovedNotice(true);
    }
  }, [selectedItems, services]);

  useEffect(() => {
    setSelectedAddressId((prev) => {
      if (prev != null) return prev;
      const def = addresses.find((a) => a.defaultAddress) ?? addresses[0];
      return def ? def.id : null;
    });
  }, [addresses]);

  // Reaching the final step: refresh slot availability so a slot that filled up while the user was
  // completing earlier steps is caught here rather than as a 409 at payment time.
  useEffect(() => {
    if (step !== 4) return;
    void qc.invalidateQueries({ queryKey: ["timeslots"] });
  }, [step, qc]);

  // If the just-refreshed availability shows a chosen slot is now full, drop it and send the user back
  // to pick another — never let checkout proceed with a full slot.
  useEffect(() => {
    if (step !== 4) return;
    const pu = pickupSlots.find((s) => s.id === selectedPickupSlot);
    const del = deliverySlots.find((s) => s.id === selectedDeliverySlot);
    const pickupFull = pu ? isSlotFull(pu) : false;
    const deliveryFull = del ? isSlotFull(del) : false;
    if (pickupFull || deliveryFull) {
      if (pickupFull) {
        setSelectedPickupSlot(null);
        setSelectedDeliverySlot(null);
      } else {
        setSelectedDeliverySlot(null);
      }
      toast.error(t("newOrder.slotJustFilled"));
      setStep(3);
    }
  }, [step, pickupSlots, deliverySlots, selectedPickupSlot, selectedDeliverySlot, setStep, t]);

  const steps = [t("newOrder.stepServices"), t("newOrder.stepDetails"), t("newOrder.stepAddress"), t("newOrder.stepSchedule"), t("newOrder.stepPayment")];

  const orderItems = Object.entries(selectedItems).map(([id, qty]) => {
    const svc = services.find((s) => s.id === Number(id));
    const unit = svc ? serviceUnitPrice(svc) : 0;
    return { serviceId: Number(id), quantity: qty, line: unit * qty };
  });

  const itemsSubtotal = orderItems.reduce((sum, item) => sum + item.line, 0);

  // Order economics mirror the backend (OrderService.createOrder) for UX only — the server stays authoritative.
  const minimumOrderAmount = site?.minimumOrderAmount ?? null;
  const { feeApplies, feeAmount, freeDeliveryReached, grandTotal, belowMinimum, missingForMinimum } =
    computeOrderEconomics(itemsSubtotal, site, fulfillmentMode);

  // Collecte et livraison à domicile : le paiement doit être encaissé avant la tournée, sinon le
  // livreur se déplace chez un client qui ne peut pas régler. Le serveur applique la même règle
  // (OrderService.createOrder) — ce garde-fou n'est qu'une aide à la saisie.
  const onSitePaymentBlocked = fulfillmentMode === "HOME_DELIVERY";

  useEffect(() => {
    if (onSitePaymentBlocked && checkoutMode === "CASH_ON_SITE") setCheckoutMode("ONLINE");
  }, [onSitePaymentBlocked, checkoutMode]);

  const toggleService = (id: number) => {
    // Express (add-on) can't be added on its own — guard in case the disabled state is bypassed.
    const svc = services.find((s) => s.id === id);
    if (!(id in selectedItems) && isExpressService(svc) && !hasRegularSelected) return;
    // Selecting a service dismisses the transient Express-removed notice.
    if (!(id in selectedItems)) setExpressRemovedNotice(false);
    setSelectedItems((prev) => {
      const next = { ...prev };
      if (next[id]) {
        delete next[id];
      } else {
        const svc = services.find((s) => s.id === id);
        next[id] = svc ? effectiveMinQuantity(svc) : 1;
      }
      return next;
    });
  };

  const updateQty = (id: number, qty: number) => {
    const svc = services.find((s) => s.id === id);
    const min = svc ? effectiveMinQuantity(svc) : 1;
    // FLAT services are fixed at quantity 1; others clamp to their minimum.
    const clamped = svc && serviceUnit(svc) === "FLAT" ? 1 : Math.max(min, qty);
    setSelectedItems((prev) => ({ ...prev, [id]: clamped }));
  };

  const canNext = () => {
    if (step === 0) return Object.keys(selectedItems).length > 0;
    if (step === 1) return true;
    // IN_STORE has no delivery address: the address step is informational only.
    if (step === 2) return isInStore || selectedAddressId !== null || showNewAddress;
    if (step === 3) {
      if (selectedPickupSlot === null || selectedDeliverySlot === null) return false;
      const pu = pickupSlots.find((s) => s.id === selectedPickupSlot);
      const de = deliverySlots.find((s) => s.id === selectedDeliverySlot);
      if (!pu || !de) return false;
      return isDeliveryValidForPickup(pu, de, turnaroundHours);
    }
    return true;
  };

  const goNext = async () => {
    setAddrError(null);
    // IN_STORE: no address to capture — advance straight past the (informational) address step.
    if (step === 2 && isInStore) {
      setStep(3);
      return;
    }
    if (step === 2 && showNewAddress) {
      if (!newAddress.street.trim() || !newAddress.city.trim() || !newAddress.postalCode.trim() || !newAddress.country.trim()) {
        setAddrError(t("newOrder.addressRequired", { defaultValue: "Remplissez tous les champs obligatoires." }));
        return;
      }
      try {
        const addr = await createAddress({
          street: newAddress.street.trim(),
          city: newAddress.city.trim(),
          postalCode: newAddress.postalCode.trim(),
          country: newAddress.country.trim(),
          defaultAddress: addresses.length === 0,
        });
        setSelectedAddressId(addr.id);
        setShowNewAddress(false);
        await qc.invalidateQueries({ queryKey: ["addresses"] });
        setStep(3);
        return;
      } catch (e) {
        setAddrError(e instanceof ApiError ? e.message : t("auth.errorGeneric"));
        return;
      }
    }
    if (step === 2 && !showNewAddress && selectedAddressId === null) {
      setAddrError(t("newOrder.pickAddress", { defaultValue: "Choisissez une adresse." }));
      return;
    }
    if (!canNext()) return;
    setStep((s) => s + 1);
  };

  /**
   * Validation de la commande : création → collecte → livraison → paiement.
   *
   * Deux protections contre les commandes en double, à l'origine du bug (une erreur 500 sur la
   * réservation laissait le bouton actif, et le second clic recréait une commande — CMD-197 et CMD-198,
   * identiques) :
   *
   * 1. Verrou synchrone (`submittingRef`) : un second clic pendant l'envoi est ignoré immédiatement,
   *    sans attendre le re-rendu qui désactive le bouton.
   * 2. Reprise idempotente : la commande créée est mémorisée, ainsi que les rendez-vous déjà réservés.
   *    Une nouvelle tentative après échec reprend la commande existante et ne rejoue que les étapes
   *    manquantes — le back-end n'a aucune idempotence sur ces appels, rejouer une réservation déjà
   *    faite créerait un rendez-vous en double.
   *
   * Exception : sur un 409 « créneau complet », le serveur annule lui-même la commande
   * (cancelOrderAfterFailedBooking). La référence mémorisée pointerait alors sur une commande annulée :
   * on l'oublie pour repartir proprement.
   */
  const handlePay = async () => {
    // HOME_DELIVERY needs an address; IN_STORE does not.
    if ((!isInStore && !selectedAddressId) || !selectedPickupSlot || !selectedDeliverySlot) return;
    if (submittingRef.current) return;
    submittingRef.current = true;
    setPaying(true);

    // Instantanés locaux : l'état React ne serait pas à jour dans ce même passage.
    let orderId = createdOrderId;
    let hasPickup = pickupBooked;
    let hasDelivery = deliveryBooked;

    try {
      if (orderId === null) {
        const items = Object.entries(selectedItems).map(([id, qty]) => ({
          serviceId: Number(id),
          quantity: qty,
        }));
        const order = await createOrder({
          items,
          instructions: instructions.trim() || undefined,
          lang,
          fulfillmentMode,
          checkoutPaymentMode: checkoutMode,
          immediateExecutionConsent: immediateConsent,
        });
        orderId = Number.parseInt(String(order.id), 10);
        setCreatedOrderId(orderId);
      }

      const addressId = isInStore ? null : Number.parseInt(String(selectedAddressId), 10);

      if (!hasPickup) {
        await bookAppointment({
          orderId,
          timeSlotId: Number(selectedPickupSlot),
          addressId,
          type: "PICKUP",
        });
        hasPickup = true;
        setPickupBooked(true);
      }
      if (!hasDelivery) {
        await bookAppointment({
          orderId,
          timeSlotId: Number(selectedDeliverySlot),
          addressId,
          type: "DELIVERY",
        });
        hasDelivery = true;
        setDeliveryBooked(true);
      }

      await qc.invalidateQueries({ queryKey: ["orders"] });
      await qc.invalidateQueries({ queryKey: ["staff-orders"] });
      await qc.invalidateQueries({ queryKey: ["order", orderId] });

      if (checkoutMode === "CASH_ON_SITE") {
        setSelectedItems({});
        setInstructions("");
        setSelectedPickupSlot(null);
        setSelectedDeliverySlot(null);
        setPickupDayKey(null);
        setDeliveryDayKey(null);
        setStep(0);
        setCheckoutMode("ONLINE");
        setImmediateConsent(false);
        clearPendingOrder();
        setOnSiteSuccess(true);
        return;
      }

      const paymentResponse = await createCheckoutSession(orderId);
      const url = paymentResponse.url;
      if (!url || typeof url !== "string") {
        throw new Error("No checkout URL returned");
      }
      clearPendingOrder();
      window.location.href = url;
    } catch (e) {
      console.error(e);
      if (e instanceof ApiError && e.status === 409) {
        // Race condition: the slot filled up between selection and submission. Refresh availability and
        // send the user back to choose another slot instead of leaving them on a failed submission.
        // Le serveur a annulé la commande de cette tentative : on repart d'une commande neuve.
        clearPendingOrder();
        await qc.invalidateQueries({ queryKey: ["timeslots"] });
        setSelectedPickupSlot(null);
        setSelectedDeliverySlot(null);
        toast.error(t("newOrder.slotJustFilled"));
        setStep(3);
      } else if (e instanceof ApiError) {
        // La commande existe déjà : on le dit, pour que l'utilisateur ne croie pas devoir tout refaire.
        // La prochaine tentative reprendra cette commande au lieu d'en créer une seconde.
        const retryHint = orderId !== null ? ` ${t("newOrder.orderKeptRetryHint")}` : "";
        toast.error(`${e.message}${e.endpoint ? ` — ${e.endpoint} (${e.status})` : ""}${retryHint}`);
      } else {
        toast.error(t("auth.errorGeneric"));
      }
    } finally {
      submittingRef.current = false;
      setPaying(false);
    }
  };

  const selectedAddr = addresses.find((a) => a.id === selectedAddressId);
  const pickupSlot = selectedPickup;
  const deliverySlot = deliverySlots.find((s) => s.id === selectedDeliverySlot);

  const formatSlotSummaryLine = (slot: TimeSlotDto) =>
    `${new Date(slot.startAt).toLocaleDateString(slotLocale, { weekday: "short", day: "numeric", month: "short" })} · ${formatSlotTimeRange(slot.startAt, slot.endAt, slotLocale)}`;

  const loadingStep0 = loadingSvc || loadingAddr;

  if (onSiteSuccess) {
    return (
      <ClientLayout>
        <div className="mx-auto max-w-lg space-y-6 px-2">
          <div className="rounded-xl border border-border bg-card p-8 text-center shadow-card">
            <div className="mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-full bg-success/15 text-success">
              <CheckCircle2 className="h-8 w-8" aria-hidden />
            </div>
            <h1 className="font-display text-xl font-bold text-foreground">{t("newOrder.onSiteSuccessTitle")}</h1>
            <p className="mt-3 text-sm leading-relaxed text-muted-foreground">{t("newOrder.onSiteSuccessBody")}</p>
            <div className="mt-8 flex flex-col gap-3 sm:flex-row sm:justify-center">
              <Button asChild className="gradient-hero border-0 text-primary-foreground">
                <Link to="/dashboard/orders">{t("newOrder.viewOrders")}</Link>
              </Button>
              <Button type="button" variant="outline" onClick={resetOrderWizard}>
                {t("newOrder.newOrderAgain")}
              </Button>
            </div>
          </div>
        </div>
      </ClientLayout>
    );
  }

  return (
    <ClientLayout>
      <div className="mx-auto max-w-2xl space-y-6">
        <div className="flex items-center justify-between">
          {steps.map((s, i) => (
            <div key={s} className="flex items-center gap-2">
              <div
                className={`flex h-8 w-8 items-center justify-center rounded-full text-sm font-semibold transition-colors ${
                  i <= step ? "gradient-hero text-primary-foreground" : "bg-muted text-muted-foreground"
                }`}
              >
                {i < step ? <Check className="h-4 w-4" /> : i + 1}
              </div>
              <span className={`hidden text-sm font-medium sm:block ${i <= step ? "text-foreground" : "text-muted-foreground"}`}>
                {s}
              </span>
              {i < steps.length - 1 && (
                <div className={`mx-2 hidden h-px w-8 sm:block ${i < step ? "bg-primary" : "bg-border"}`} />
              )}
            </div>
          ))}
        </div>

        {loadingStep0 && step === 0 && (
          <p className="text-center text-sm text-muted-foreground">…</p>
        )}

        <div className="rounded-xl border border-border bg-card p-6 shadow-card">
          {step === 0 && (
            <div className="space-y-4">
              <div className="space-y-3">
                <h2 className="font-display text-lg font-semibold text-foreground">{t("newOrder.fulfillmentTitle")}</h2>
                <RadioGroup
                  value={fulfillmentMode}
                  onValueChange={(v) => setFulfillmentMode(v as FulfillmentMode)}
                  className="grid gap-3 md:grid-cols-2"
                >
                  <label
                    htmlFor="fulfil-home"
                    className={`flex cursor-pointer flex-col gap-1 rounded-xl border-2 p-4 transition-all ${
                      fulfillmentMode === "HOME_DELIVERY" ? "border-primary bg-primary/5 shadow-sm" : "border-border hover:border-primary/40"
                    }`}
                  >
                    <div className="flex items-start gap-3">
                      <RadioGroupItem value="HOME_DELIVERY" id="fulfil-home" className="mt-1" />
                      <Home className="h-5 w-5 shrink-0 text-primary" aria-hidden />
                      <div className="min-w-0 flex-1 text-left">
                        <p className="text-sm font-semibold text-foreground">{t("newOrder.fulfillmentHomeTitle")}</p>
                        <p className="mt-1 text-xs text-muted-foreground">{t("newOrder.fulfillmentHomeDesc")}</p>
                      </div>
                    </div>
                  </label>
                  <label
                    htmlFor="fulfil-store"
                    className={`flex cursor-pointer flex-col gap-1 rounded-xl border-2 p-4 transition-all ${
                      fulfillmentMode === "IN_STORE" ? "border-primary bg-primary/5 shadow-sm" : "border-border hover:border-primary/40"
                    }`}
                  >
                    <div className="flex items-start gap-3">
                      <RadioGroupItem value="IN_STORE" id="fulfil-store" className="mt-1" />
                      <Home className="h-5 w-5 shrink-0 text-primary" aria-hidden />
                      <div className="min-w-0 flex-1 text-left">
                        <p className="text-sm font-semibold text-foreground">{t("newOrder.fulfillmentStoreTitle")}</p>
                        <p className="mt-1 text-xs text-muted-foreground">{t("newOrder.fulfillmentStoreDesc")}</p>
                        {site?.address?.trim() && (
                          <p className="mt-1 whitespace-pre-line text-xs font-medium text-foreground">{site.address.trim()}</p>
                        )}
                      </div>
                    </div>
                  </label>
                </RadioGroup>
              </div>

              {!isInStore && site?.deliveryFee != null && site?.freeDeliveryThreshold != null && site.deliveryFee > 0 && (
                <p className="rounded-md border border-primary/20 bg-primary/5 px-3 py-2 text-sm text-foreground">
                  {t("newOrder.deliveryFeeBanner", {
                    threshold: site.freeDeliveryThreshold.toFixed(2),
                    fee: site.deliveryFee.toFixed(2),
                  })}
                </p>
              )}

              <h2 className="font-display text-lg font-semibold text-foreground">{t("newOrder.chooseServices")}</h2>
              <div className="grid gap-3 sm:grid-cols-2">
                {services.map((svc) => {
                  const isSelected = svc.id in selectedItems;
                  const Icon = serviceIcon(svc);
                  const unitPrice = serviceUnitPrice(svc);
                  const pu = serviceUnit(svc);
                  const suffix = priceUnitSuffix(t, pu);
                  const minLabel = minQuantityLabel(t, pu, svc.minQuantity);
                  const delayLabel = serviceDelayLabel(t, svc.estimatedDelayHours);
                  // Express (add-on) is locked until a regular service is selected.
                  const expressLocked = isExpressService(svc) && !hasRegularSelected;
                  return (
                    <button
                      key={svc.id}
                      type="button"
                      disabled={expressLocked}
                      onClick={() => toggleService(svc.id)}
                      className={`flex items-center gap-4 rounded-xl border-2 p-4 text-left transition-all ${
                        expressLocked
                          ? "cursor-not-allowed border-border bg-muted/40 opacity-60"
                          : isSelected
                            ? "border-primary bg-primary/5"
                            : "border-border hover:border-primary/30"
                      }`}
                    >
                      <div className={`flex h-10 w-10 items-center justify-center rounded-lg ${isSelected ? "bg-primary/10" : "bg-muted"}`}>
                        <Icon className={`h-5 w-5 ${isSelected ? "text-primary" : "text-muted-foreground"}`} />
                      </div>
                      <div className="flex-1">
                        <p className="text-sm font-medium text-foreground">{svc.name}</p>
                        <p className="text-xs text-muted-foreground">
                          {unitPrice.toFixed(2)}€{suffix ? ` ${suffix}` : ""}
                          {minLabel ? ` — ${minLabel}` : ""}
                        </p>
                        {delayLabel && <p className="text-xs text-muted-foreground">{delayLabel}</p>}
                        {expressLocked && (
                          expressRemovedNotice ? (
                            <p className="mt-1 flex items-center gap-1 text-xs text-info">
                              <Info className="h-3 w-3 shrink-0" aria-hidden />
                              <span>{t("newOrder.expressRemoved")}</span>
                            </p>
                          ) : (
                            <p className="mt-1 text-xs text-muted-foreground italic">{t("newOrder.expressNeedsService")}</p>
                          )
                        )}
                      </div>
                      {isSelected && (
                        <div className="flex h-6 w-6 items-center justify-center rounded-full bg-primary">
                          <Check className="h-3 w-3 text-primary-foreground" />
                        </div>
                      )}
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          {step === 1 && (
            <div className="space-y-4">
              <h2 className="font-display text-lg font-semibold text-foreground">{t("newOrder.quantityInstructions")}</h2>
              {Object.entries(selectedItems).map(([idStr, qty]) => {
                const id = Number(idStr);
                const svc = services.find((s) => s.id === id);
                const Icon = serviceIcon(svc ?? {});
                const unit = svc ? serviceUnitPrice(svc) : 0;
                const pu = svc ? serviceUnit(svc) : "PER_ITEM";
                const min = svc ? effectiveMinQuantity(svc) : 1;
                const qtySuffix = quantityUnitSuffix(t, pu);
                const isFlat = pu === "FLAT";
                return (
                  <div key={id} className="flex items-center justify-between rounded-lg border border-border p-4">
                    <div className="flex items-center gap-3">
                      <Icon className="h-5 w-5 text-primary" />
                      <div>
                        <span className="text-sm font-medium text-foreground">
                          {svc?.name ?? `#${id}`}
                        </span>
                        <p className="text-xs text-muted-foreground">{(unit * qty).toFixed(2)}€</p>
                      </div>
                    </div>
                    {isFlat ? (
                      <span className="text-sm font-semibold text-foreground">1</span>
                    ) : (
                      <div className="flex items-center gap-2">
                        <Button
                          variant="outline"
                          size="sm"
                          type="button"
                          disabled={qty <= min}
                          onClick={() => updateQty(id, qty - 1)}
                        >
                          -
                        </Button>
                        <span className="min-w-[3.5rem] text-center text-sm font-semibold text-foreground">
                          {qty}{qtySuffix ? ` ${qtySuffix}` : ""}
                        </span>
                        <Button variant="outline" size="sm" type="button" onClick={() => updateQty(id, qty + 1)}>
                          +
                        </Button>
                      </div>
                    )}
                  </div>
                );
              })}
              <div className="space-y-2">
                <Label>{t("newOrder.specialInstructions")}</Label>
                <Textarea
                  placeholder={t("newOrder.instructionsPlaceholder")}
                  value={instructions}
                  onChange={(e) => setInstructions(e.target.value)}
                />
              </div>
            </div>
          )}

          {step === 2 && isInStore && (
            <div className="space-y-4">
              <h2 className="font-display text-lg font-semibold text-foreground">{t("newOrder.fulfillmentStoreTitle")}</h2>
              <div className="flex items-start gap-3 rounded-xl border border-border bg-muted/40 p-4">
                <Home className="mt-0.5 h-5 w-5 shrink-0 text-primary" aria-hidden />
                <div>
                  <p className="text-sm font-medium text-foreground">{t("newOrder.inStoreNoAddress")}</p>
                  {site?.address?.trim() && (
                    <p className="mt-1 whitespace-pre-line text-sm text-muted-foreground">{site.address.trim()}</p>
                  )}
                </div>
              </div>
            </div>
          )}

          {step === 2 && !isInStore && (
            <div className="space-y-4">
              <h2 className="font-display text-lg font-semibold text-foreground">{t("newOrder.addressTitle")}</h2>
              {addrError && (
                <p className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-sm text-destructive">{addrError}</p>
              )}
              <div className="space-y-3">
                {addresses.map((addr) => (
                  <button
                    key={addr.id}
                    type="button"
                    onClick={() => {
                      setSelectedAddressId(addr.id);
                      setShowNewAddress(false);
                    }}
                    className={`flex w-full items-center gap-4 rounded-xl border-2 p-4 text-left transition-all ${
                      selectedAddressId === addr.id && !showNewAddress ? "border-primary bg-primary/5" : "border-border hover:border-primary/30"
                    }`}
                  >
                    <div
                      className={`flex h-10 w-10 items-center justify-center rounded-lg ${
                        selectedAddressId === addr.id && !showNewAddress ? "bg-primary/10" : "bg-muted"
                      }`}
                    >
                      <Home className={`h-5 w-5 ${selectedAddressId === addr.id && !showNewAddress ? "text-primary" : "text-muted-foreground"}`} />
                    </div>
                    <div className="flex-1">
                      <p className="text-sm font-medium text-foreground">{addr.street}</p>
                      <p className="text-xs text-muted-foreground">{formatAddressLine(addr)}</p>
                    </div>
                    {addr.defaultAddress && (
                      <span className="rounded-full bg-accent/10 px-2 py-0.5 text-xs font-medium text-accent">{t("newOrder.default")}</span>
                    )}
                    {selectedAddressId === addr.id && !showNewAddress && (
                      <div className="flex h-6 w-6 items-center justify-center rounded-full bg-primary">
                        <Check className="h-3 w-3 text-primary-foreground" />
                      </div>
                    )}
                  </button>
                ))}
              </div>

              <button
                type="button"
                onClick={() => setShowNewAddress(!showNewAddress)}
                className="flex items-center gap-2 text-sm font-medium text-primary hover:underline"
              >
                <Plus className="h-4 w-4" /> {t("newOrder.addAddress")}
              </button>

              {showNewAddress && (
                <div className="space-y-3 rounded-lg border border-border p-4">
                  <div className="space-y-2">
                    <Label>{t("newOrder.street")}</Label>
                    <Input
                      placeholder={t("newOrder.streetPlaceholder")}
                      value={newAddress.street}
                      onChange={(e) => setNewAddress((p) => ({ ...p, street: e.target.value }))}
                    />
                  </div>
                  <div className="grid grid-cols-2 gap-3">
                    <div className="space-y-2">
                      <Label>{t("newOrder.city")}</Label>
                      <Input
                        placeholder={t("newOrder.cityPlaceholder")}
                        value={newAddress.city}
                        onChange={(e) => setNewAddress((p) => ({ ...p, city: e.target.value }))}
                      />
                    </div>
                    <div className="space-y-2">
                      <Label>{t("newOrder.zipCode")}</Label>
                      <Input
                        placeholder={t("newOrder.zipCodePlaceholder")}
                        value={newAddress.postalCode}
                        onChange={(e) => setNewAddress((p) => ({ ...p, postalCode: e.target.value }))}
                      />
                    </div>
                  </div>
                  <div className="space-y-2">
                    <Label>{t("profile.country", { defaultValue: "Pays" })}</Label>
                    <Input value={newAddress.country} onChange={(e) => setNewAddress((p) => ({ ...p, country: e.target.value }))} />
                  </div>
                </div>
              )}
            </div>
          )}

          {step === 3 && (
            <div className="space-y-6">
              <h2 className="font-display text-lg font-semibold text-foreground">{t("newOrder.scheduleTitle")}</h2>

              {(loadingPickup || loadingDelivery) && (
                <p className="text-sm text-muted-foreground">…</p>
              )}

              <div className="space-y-4">
                <Label className="text-base font-semibold">{t(isInStore ? "newOrder.dropoffSlot" : "newOrder.pickupSlot")}</Label>
                {pickupSlots.length === 0 && !loadingPickup ? (
                  <p className="text-sm text-muted-foreground">{t("newOrder.noSlots")}</p>
                ) : (
                  <div className="flex flex-col gap-5 lg:flex-row lg:items-start">
                    <SlotCalendar
                      locale={slotLocale}
                      enabledDateKeys={pickupEnabledDays}
                      selectedDateKey={pickupActiveDay}
                      onSelectDate={handlePickupDaySelect}
                      prevLabel={t("newOrder.previousMonth")}
                      nextLabel={t("newOrder.nextMonth")}
                    />
                    <div className="flex-1 space-y-3">
                      {pickupActiveDay ? (
                        <>
                          <p className="text-sm font-medium text-foreground">
                            {formatDayKeyLong(pickupActiveDay, slotLocale)}
                          </p>
                          {pickupDaySlots.length === 0 ? (
                            <p className="text-sm text-muted-foreground">{t("newOrder.noSlotThisDay")}</p>
                          ) : (
                            <SlotPickerList
                              slots={pickupDaySlots}
                              selectedSlotId={selectedPickupSlot}
                              onSelect={handlePickupSlotSelect}
                              locale={slotLocale}
                              fullLabel={t("newOrder.slotFull")}
                              fullTitle={t("newOrder.slotFullTitle")}
                            />
                          )}
                        </>
                      ) : (
                        <p className="text-sm text-muted-foreground">{t("newOrder.pickDayHint")}</p>
                      )}
                    </div>
                  </div>
                )}
              </div>

              <div className="space-y-4 border-t border-border pt-6">
                <div>
                  <Label className="text-base font-semibold">{t(isInStore ? "newOrder.collectionSlot" : "newOrder.deliverySlot")}</Label>
                  <p className="mt-1 text-xs text-muted-foreground">
                    {t(isInStore ? "newOrder.collectionRuleHint" : "newOrder.deliveryRuleHint", { hours: turnaroundHours })}
                  </p>
                </div>
                {!selectedPickup ? (
                  <p className="text-sm text-muted-foreground">{t("newOrder.selectPickupFirst")}</p>
                ) : deliverySlots.length === 0 && !loadingDelivery ? (
                  <p className="text-sm text-muted-foreground">{t("newOrder.noSlots")}</p>
                ) : (
                  <div className="flex flex-col gap-5 lg:flex-row lg:items-start">
                    <SlotCalendar
                      locale={slotLocale}
                      enabledDateKeys={deliveryEnabledDays}
                      selectedDateKey={deliveryActiveDay}
                      onSelectDate={handleDeliveryDaySelect}
                      prevLabel={t("newOrder.previousMonth")}
                      nextLabel={t("newOrder.nextMonth")}
                    />
                    <div className="flex-1 space-y-3">
                      {deliveryActiveDay ? (
                        <>
                          <p className="text-sm font-medium text-foreground">
                            {formatDayKeyLong(deliveryActiveDay, slotLocale)}
                          </p>
                          {deliveryDaySlots.length === 0 ? (
                            <p className="text-sm text-muted-foreground">{t("newOrder.noSlotThisDay")}</p>
                          ) : (
                            <SlotPickerList
                              slots={deliveryDaySlots}
                              selectedSlotId={selectedDeliverySlot}
                              onSelect={(slot) => setSelectedDeliverySlot(slot.id)}
                              locale={slotLocale}
                              fullLabel={t("newOrder.slotFull")}
                              fullTitle={t("newOrder.slotFullTitle")}
                              extraDisabledReason={(slot) =>
                                selectedPickup && !isDeliveryValidForPickup(selectedPickup, slot, turnaroundHours)
                                  ? t("newOrder.slotTooSoon", { hours: turnaroundHours })
                                  : null
                              }
                            />
                          )}
                        </>
                      ) : (
                        <p className="text-sm text-muted-foreground">{t("newOrder.pickDayHint")}</p>
                      )}
                    </div>
                  </div>
                )}
              </div>
            </div>
          )}

          {step === 4 && (
            <div className="space-y-4">
              <h2 className="font-display text-lg font-semibold text-foreground">{t("newOrder.summaryTitle")}</h2>
              <div className="space-y-3">
                <Label className="text-base font-semibold">{t("newOrder.payMethodTitle")}</Label>
                <RadioGroup
                  value={checkoutMode}
                  onValueChange={(v) => setCheckoutMode(v as CheckoutPaymentMode)}
                  className="grid gap-3 md:grid-cols-2"
                >
                  <label
                    htmlFor="checkout-online"
                    className={`flex cursor-pointer flex-col gap-2 rounded-xl border-2 p-4 transition-all ${
                      checkoutMode === "ONLINE" ? "border-primary bg-primary/5 shadow-sm" : "border-border hover:border-primary/40"
                    }`}
                  >
                    <div className="flex items-start gap-3">
                      <RadioGroupItem value="ONLINE" id="checkout-online" className="mt-1" />
                      <CreditCard className="h-6 w-6 shrink-0 text-primary" aria-hidden />
                      <div className="min-w-0 flex-1 text-left">
                        <p className="text-sm font-semibold text-foreground">{t("newOrder.payOnlineTitle")}</p>
                        <p className="mt-1 text-xs text-muted-foreground">{t("newOrder.payOnlineDesc")}</p>
                      </div>
                    </div>
                  </label>
                  <label
                    htmlFor="checkout-onsite"
                    aria-disabled={onSitePaymentBlocked}
                    className={`flex flex-col gap-2 rounded-xl border-2 p-4 transition-all ${
                      onSitePaymentBlocked
                        ? "cursor-not-allowed border-border bg-muted/30 opacity-60"
                        : checkoutMode === "CASH_ON_SITE"
                          ? "cursor-pointer border-primary bg-primary/5 shadow-sm"
                          : "cursor-pointer border-border hover:border-primary/40"
                    }`}
                  >
                    <div className="flex items-start gap-3">
                      <RadioGroupItem
                        value="CASH_ON_SITE"
                        id="checkout-onsite"
                        className="mt-1"
                        disabled={onSitePaymentBlocked}
                      />
                      <Banknote className="h-6 w-6 shrink-0 text-primary" aria-hidden />
                      <div className="min-w-0 flex-1 text-left">
                        <p className="text-sm font-semibold text-foreground">{t("newOrder.payOnSiteTitle")}</p>
                        <p className="mt-1 text-xs text-muted-foreground">{t("newOrder.payOnSiteDesc")}</p>
                        {onSitePaymentBlocked && (
                          <p className="mt-2 text-xs font-medium text-foreground">
                            {t("newOrder.payOnSiteHomeDeliveryBlocked")}
                          </p>
                        )}
                      </div>
                    </div>
                  </label>
                </RadioGroup>
              </div>
              <div className="space-y-3 rounded-lg bg-muted/50 p-4">
                {orderItems.map((item) => {
                  const svc = services.find((s) => s.id === item.serviceId);
                  return (
                    <div key={item.serviceId} className="flex items-center justify-between text-sm">
                      <span className="text-foreground">
                        {svc?.name ?? `#${item.serviceId}`} × {item.quantity}
                      </span>
                      <span className="font-medium text-foreground">{item.line.toFixed(2)}€</span>
                    </div>
                  );
                })}
                <div className="flex items-center justify-between border-t border-border pt-3 text-sm text-muted-foreground">
                  <span>{t("newOrder.itemsSubtotal")}</span>
                  <span>{itemsSubtotal.toFixed(2)}€</span>
                </div>
                {feeApplies && (
                  <div className="flex items-center justify-between text-sm font-medium text-destructive">
                    <span>{t("newOrder.deliveryFee")}</span>
                    <span>+{feeAmount.toFixed(2)}€</span>
                  </div>
                )}
                {freeDeliveryReached && (
                  <div className="flex items-center justify-between text-sm text-success">
                    <span>{t("newOrder.deliveryFee")}</span>
                    <span>{t("newOrder.freeDelivery")}</span>
                  </div>
                )}
                <div className="flex items-center justify-between border-t border-border pt-3 font-display font-bold text-foreground">
                  <span>{t("newOrder.estimatedTotal")}</span>
                  <span>{grandTotal.toFixed(2)}€</span>
                </div>
              </div>

              {belowMinimum && (
                <p className="rounded-md border border-warning/30 bg-warning/10 px-3 py-2 text-sm text-warning">
                  {t("newOrder.minimumOrderNotice", {
                    amount: missingForMinimum.toFixed(2),
                    minimum: (minimumOrderAmount as number).toFixed(2),
                  })}
                </p>
              )}


              <div className="space-y-2 rounded-lg border border-border p-4 text-sm">
                {isInStore ? (
                  <p className="text-muted-foreground">
                    <strong className="text-foreground">{t("newOrder.fulfillmentStoreTitle")} :</strong>{" "}
                    {site?.address?.trim() || t("newOrder.inStoreNoAddress")}
                  </p>
                ) : (
                  selectedAddr && (
                    <p className="text-muted-foreground">
                      <strong className="text-foreground">{t("newOrder.address")} :</strong> {formatAddressLine(selectedAddr)}
                    </p>
                  )
                )}
                {pickupSlot && (
                  <p className="text-muted-foreground">
                    <strong className="text-foreground">{t(isInStore ? "newOrder.dropoffSlot" : "newOrder.pickup")} :</strong> {formatSlotSummaryLine(pickupSlot)}
                  </p>
                )}
                {deliverySlot && (
                  <p className="text-muted-foreground">
                    <strong className="text-foreground">{t(isInStore ? "newOrder.collectionSlot" : "newOrder.delivery")} :</strong> {formatSlotSummaryLine(deliverySlot)}
                  </p>
                )}
                {instructions && (
                  <p className="text-muted-foreground">
                    <strong className="text-foreground">{t("newOrder.instructions")} :</strong> {instructions}
                  </p>
                )}
              </div>

              <p className="text-xs text-muted-foreground">
                {t("newOrder.totalLegalLine", legalVars)}
              </p>

              <label htmlFor="withdrawal-consent" className="flex cursor-pointer items-start gap-3 rounded-lg border border-border p-4">
                <Checkbox
                  id="withdrawal-consent"
                  checked={immediateConsent}
                  onCheckedChange={(checked) => setImmediateConsent(checked === true)}
                  className="mt-0.5"
                />
                <span className="text-sm text-muted-foreground">{t("newOrder.withdrawalConsent")}</span>
              </label>

              <Button
                type="button"
                className="w-full gap-2 gradient-hero border-0 text-primary-foreground hover:opacity-90"
                size="lg"
                disabled={paying || !immediateConsent || belowMinimum}
                onClick={() => void handlePay()}
              >
                {checkoutMode === "ONLINE" ? (
                  <>
                    <CreditCard className="h-4 w-4" aria-hidden />
                    {paying ? "…" : `${t("newOrder.payOnlineBtn")} · ${grandTotal.toFixed(2)} €`}
                  </>
                ) : (
                  <>
                    <Banknote className="h-4 w-4" aria-hidden />
                    {paying ? "…" : t("newOrder.confirmOnSiteBtn")}
                  </>
                )}
              </Button>
            </div>
          )}
        </div>

        <div className="flex justify-between">
          <Button
            variant="outline"
            onClick={() => (step === 0 ? navigate("/dashboard") : setStep(step - 1))}
            className="gap-2"
          >
            <ArrowLeft className="h-4 w-4" /> {t("newOrder.back")}
          </Button>
          {step < 4 && (
            <Button type="button" onClick={() => void goNext()} disabled={!canNext()} className="gap-2">
              {t("newOrder.next")} <ArrowRight className="h-4 w-4" />
            </Button>
          )}
        </div>
      </div>
    </ClientLayout>
  );
};

export default NewOrderPage;
