import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import { describe, it, expect, vi, beforeEach } from "vitest";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter, Routes, Route } from "react-router-dom";
import "@/i18n";
import type { TimeSlotDto } from "@/types";

/**
 * Régression « double commande ».
 *
 * Reproduction du terrain : POST /api/appointments a renvoyé 500, le bouton de confirmation est resté
 * actif, et deux clics ont produit CMD-197 ET CMD-198 — deux commandes identiques à 70,00 €.
 *
 * Deux protections sont vérifiées ici :
 *  1. pendant l'envoi, le bouton est désactivé et un second clic ne déclenche rien ;
 *  2. après un échec en cours de route, une nouvelle tentative REPREND la commande déjà créée au lieu
 *     d'en créer une seconde, et ne rejoue que l'étape manquante.
 *
 * Le calendrier et la liste de créneaux sont remplacés par des boutons simples : le sujet du test est
 * l'orchestration de NewOrderPage, pas la grille de dates (déjà couverte par SlotCalendar.test).
 */

vi.mock("@/components/layouts/ClientLayout", () => ({
  default: ({ children }: { children: React.ReactNode }) => <div>{children}</div>,
}));

const SERVICE = {
  id: 1,
  name: "Chemise",
  description: null,
  price: 35,
  pricingUnit: "PER_ITEM" as const,
  minQuantity: 1,
  systemCode: null,
};

/** Deux jours francs entre collecte et livraison : la règle de délai (48 h) est respectée. */
function isoAt(dayOffset: number, hour: number): string {
  const d = new Date();
  d.setDate(d.getDate() + dayOffset);
  d.setHours(hour, 0, 0, 0);
  return d.toISOString();
}

const PICKUP_SLOT: TimeSlotDto = {
  id: 11,
  slotType: "PICKUP",
  startAt: isoAt(2, 9),
  endAt: isoAt(2, 11),
  capacityMax: 5,
  remainingCapacity: 5,
  active: true,
};
const DELIVERY_SLOT: TimeSlotDto = {
  id: 22,
  slotType: "DELIVERY",
  startAt: isoAt(6, 9),
  endAt: isoAt(6, 11),
  capacityMax: 5,
  remainingCapacity: 5,
  active: true,
};

vi.mock("@/services/services", () => ({ getServices: vi.fn(async () => [SERVICE]) }));
vi.mock("@/services/addresses", () => ({ getAddresses: vi.fn(async () => []), createAddress: vi.fn() }));
vi.mock("@/services/timeslots", () => ({
  getTimeSlots: vi.fn(async (type: "PICKUP" | "DELIVERY") =>
    type === "PICKUP" ? [PICKUP_SLOT] : [DELIVERY_SLOT]
  ),
}));
vi.mock("@/services/orders", () => ({ createOrder: vi.fn() }));
vi.mock("@/services/payments", () => ({ createCheckoutSession: vi.fn() }));
vi.mock("@/services/appointments", () => ({ bookAppointment: vi.fn() }));
vi.mock("@/components/ui/sonner", () => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock("@/hooks/usePublicGlobalSettings", () => ({
  usePublicGlobalSettings: () => ({ data: { companyName: "NHCWash", address: "Avenue Dailly 111" } }),
}));

// Calendrier et liste de créneaux réduits à des boutons déterministes.
vi.mock("@/components/order/SlotCalendar", () => ({
  SlotCalendar: ({
    enabledDateKeys,
    onSelectDate,
  }: {
    enabledDateKeys: Set<string>;
    onSelectDate: (k: string) => void;
  }) => (
    <div>
      {[...enabledDateKeys].map((k) => (
        <button key={k} type="button" onClick={() => onSelectDate(k)}>
          day-{k}
        </button>
      ))}
    </div>
  ),
}));
vi.mock("@/components/order/SlotPickerList", () => ({
  isSlotFull: () => false,
  SlotPickerList: ({ slots, onSelect }: { slots: TimeSlotDto[]; onSelect: (s: TimeSlotDto) => void }) => (
    <div>
      {slots.map((s) => (
        <button key={s.id} type="button" onClick={() => onSelect(s)}>
          slot-{s.id}
        </button>
      ))}
    </div>
  ),
}));

import NewOrderPage from "./NewOrderPage";
import { createOrder } from "@/services/orders";
import { bookAppointment } from "@/services/appointments";
import { createCheckoutSession } from "@/services/payments";

function renderWizard() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={["/dashboard/new-order"]}>
        <Routes>
          <Route path="/dashboard/new-order" element={<NewOrderPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

/** Le bouton de confirmation porte le total (« … · 70.00 € »). */
const confirmButton = () => screen.getAllByRole("button").find((b) => /€/.test(b.textContent ?? ""));
const clickText = (re: RegExp) => fireEvent.click(screen.getByText(re));
const next = () => fireEvent.click(screen.getByRole("button", { name: /suivant|next|volgende|weiter/i }));

/**
 * Amène le tunnel jusqu'à l'écran de confirmation, en retrait magasin (pas d'adresse à saisir) et
 * paiement sur place — exactement le parcours qui a produit le doublon.
 */
async function driveToCheckout() {
  renderWizard();

  // Étape 0 : mode de remise + un service. Le retrait en magasin évite d'avoir à saisir une adresse.
  await screen.findByText(/Chemise/);
  fireEvent.click(document.getElementById("fulfil-store")!);
  clickText(/Chemise/);
  next();

  // Étape 1 (quantités) puis étape 2 (info magasin) : rien à saisir.
  next();
  next();

  // Étape 3 : un jour puis un créneau, pour la collecte et pour la livraison.
  const dayButtons = await screen.findAllByText(/^day-/);
  fireEvent.click(dayButtons[0]);
  fireEvent.click(await screen.findByText("slot-11"));

  const allDays = await screen.findAllByText(/^day-/);
  fireEvent.click(allDays[allDays.length - 1]);
  fireEvent.click(await screen.findByText("slot-22"));
  next();

  // Étape 4 : consentement à l'exécution immédiate, obligatoire pour activer le bouton.
  const consent = await screen.findByRole("checkbox");
  fireEvent.click(consent);
  await waitFor(() => expect(confirmButton()).toBeEnabled());
}

describe("NewOrderPage — validation à envoi unique", () => {
  beforeEach(() => vi.clearAllMocks());

  it("désactive le bouton pendant l'envoi et ne crée qu'une seule commande sur un double-clic", async () => {
    // createOrder volontairement lent : le second clic tombe pendant l'envoi.
    let releaseOrder: (v: unknown) => void = () => {};
    vi.mocked(createOrder).mockImplementation(
      () => new Promise((resolve) => { releaseOrder = resolve; }) as Promise<never>
    );
    vi.mocked(bookAppointment).mockResolvedValue({} as never);

    await driveToCheckout();

    // On garde la référence au nœud : pendant l'envoi le libellé devient « … » et ne contient plus
    // le total, donc le sélecteur par montant ne le retrouverait pas.
    const button = confirmButton()!;
    fireEvent.click(button);
    fireEvent.click(button); // double-clic immédiat, avant tout re-rendu

    await waitFor(() => expect(button).toBeDisabled());
    expect(createOrder).toHaveBeenCalledTimes(1);

    releaseOrder({ id: 197 });
    await waitFor(() => expect(bookAppointment).toHaveBeenCalled());
    expect(createOrder).toHaveBeenCalledTimes(1);
  });

  it("après un échec de réservation, réessayer REPREND la commande au lieu d'en créer une seconde", async () => {
    vi.mocked(createOrder).mockResolvedValue({ id: 197 } as never);
    // Collecte acceptée, livraison en erreur (le 500 observé en production).
    vi.mocked(bookAppointment)
      .mockResolvedValueOnce({} as never)
      .mockRejectedValueOnce(new Error("boom"));

    await driveToCheckout();

    fireEvent.click(confirmButton()!);
    await waitFor(() => expect(confirmButton()).toBeEnabled());

    expect(createOrder).toHaveBeenCalledTimes(1);
    expect(bookAppointment).toHaveBeenCalledTimes(2);

    // Nouvelle tentative : cette fois la livraison passe et le paiement s'initialise.
    vi.mocked(bookAppointment).mockResolvedValue({} as never);
    vi.mocked(createCheckoutSession).mockResolvedValue({ url: "https://checkout.stripe.test/s" } as never);
    fireEvent.click(confirmButton()!);

    await waitFor(() => expect(bookAppointment).toHaveBeenCalledTimes(3));

    // Le point central : AUCUNE seconde commande. C'est ce qui produisait CMD-197 et CMD-198.
    expect(createOrder).toHaveBeenCalledTimes(1);
    // Et la collecte, déjà réservée, n'est pas rejouée : le 3e appel est bien la livraison.
    expect(vi.mocked(bookAppointment).mock.calls[2][0]).toMatchObject({
      orderId: 197,
      type: "DELIVERY",
    });
  });
});
