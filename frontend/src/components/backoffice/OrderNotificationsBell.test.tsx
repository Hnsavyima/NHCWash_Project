import { render, screen, fireEvent, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { describe, it, expect, vi, beforeEach } from "vitest";
import OrderNotificationsBell from "./OrderNotificationsBell";
import type { OrderDto, OrderItemDto, StaffNotificationDto } from "@/types";

/** `t` renvoie la clé (et le compte) : les assertions portent sur les clés i18n, pas sur le français. */
vi.mock("react-i18next", () => ({
  useTranslation: () => ({
    t: (key: string, opts?: { count?: number }) =>
      typeof opts?.count === "number" ? `${key}:${opts.count}` : key,
    i18n: { language: "fr" },
  }),
}));

const useStaffNotifications = vi.fn();
vi.mock("@/hooks/useStaffNotifications", () => ({
  useStaffNotifications: () => useStaffNotifications(),
  STAFF_NOTIFICATIONS_QUERY_KEY: ["staff-notifications"],
}));

const useStaffOrders = vi.fn();
vi.mock("@/hooks/useStaffOrders", () => ({
  useStaffOrders: () => useStaffOrders(),
}));

const markStaffNotificationRead = vi.fn();
const markAllStaffNotificationsRead = vi.fn();
vi.mock("@/services/staffNotifications", () => ({
  markStaffNotificationRead: (id: number) => markStaffNotificationRead(id),
  markAllStaffNotificationsRead: () => markAllStaffNotificationsRead(),
}));

const notification = (over: Partial<StaffNotificationDto>): StaffNotificationDto => ({
  id: over.id ?? 1,
  type: "ORDER_PLACED",
  orderId: over.orderId ?? 910,
  orderReference: over.orderReference ?? "CMD-910",
  clientName: over.clientName ?? "Jean Dupont",
  totalAmount: over.totalAmount ?? 35.5,
  orderStatus: over.orderStatus ?? "PENDING",
  createdAt: over.createdAt ?? "2026-08-01T15:54:18",
  readAt: over.readAt ?? null,
  ...over,
});

const orderItem = (name: string): OrderItemDto => ({
  serviceName: name,
  resolvedServiceName: name,
  quantity: 1,
  unitPrice: 10,
});

const order = (over: Partial<OrderDto>): OrderDto => ({
  id: over.id ?? 1,
  status: over.status ?? "PENDING",
  totalPrice: over.totalPrice ?? 10,
  createdAt: over.createdAt ?? "2026-08-01T10:00:00",
  instructions: null,
  items: over.items ?? [orderItem("Repassage")],
  paymentStatus: over.paymentStatus ?? "PENDING",
  ...over,
});

function setData(
  items: StaffNotificationDto[],
  unreadCount: number,
  extra: Record<string, unknown> = {},
) {
  useStaffNotifications.mockReturnValue({
    data: { items, unreadCount },
    isLoading: false,
    isError: false,
    ...extra,
  });
}

/** Section 2 : commandes du personnel. Par défaut vide, pour ne pas polluer les cas notifications. */
function setOrders(orders: OrderDto[] = []) {
  useStaffOrders.mockReturnValue({ data: orders, isLoading: false, isError: false });
}

function renderBell() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <OrderNotificationsBell />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const openPanel = () => fireEvent.click(screen.getByRole("button", { name: /notifications.open/ }));

beforeEach(() => {
  useStaffNotifications.mockReset();
  useStaffOrders.mockReset();
  setOrders();
  markStaffNotificationRead.mockReset().mockResolvedValue({ unreadCount: 0 });
  markAllStaffNotificationsRead.mockReset().mockResolvedValue({ unreadCount: 0 });
});

describe("OrderNotificationsBell — pastille", () => {
  it("affiche le nombre de non-lues fourni par le serveur", () => {
    setData([notification({ id: 1 })], 3);
    renderBell();
    expect(screen.getByText("3")).toBeInTheDocument();
  });

  it("masque entièrement la pastille à zéro", () => {
    setData([notification({ id: 1, readAt: "2026-08-01T16:00:00" })], 0);
    renderBell();
    expect(screen.queryByText("0")).not.toBeInTheDocument();
    expect(screen.getByText("backoffice.notifications.unread:0")).toBeInTheDocument();
  });

  it("plafonne l'affichage à 99+", () => {
    setData([], 120);
    renderBell();
    expect(screen.getByText("99+")).toBeInTheDocument();
  });

  it("le déclencheur est un vrai <button type=button>", () => {
    setData([], 0);
    renderBell();
    const trigger = screen.getByRole("button", { name: /notifications.open/ });
    expect(trigger.tagName).toBe("BUTTON");
    expect(trigger).toHaveAttribute("type", "button");
  });
});

describe("OrderNotificationsBell — panneau", () => {
  it("liste les notifications avec référence, client, total et badge de statut", () => {
    setData([notification({ id: 1, orderReference: "CMD-910", orderStatus: "PENDING" })], 1);
    renderBell();
    openPanel();
    const entry = screen.getByRole("link");
    expect(within(entry).getByText("CMD-910")).toBeInTheDocument();
    expect(within(entry).getByText("Jean Dupont")).toBeInTheDocument();
    expect(within(entry).getByText("35.50€")).toBeInTheDocument();
    expect(within(entry).getByText("fulfillmentStatus.PENDING")).toBeInTheDocument();
  });

  it("chaque entrée pointe vers le détail de sa commande", () => {
    setData([notification({ id: 1, orderId: 910 }), notification({ id: 2, orderId: 42 })], 2);
    renderBell();
    openPanel();
    expect(screen.getAllByRole("link").map((a) => a.getAttribute("href"))).toEqual([
      "/backoffice/orders/910",
      "/backoffice/orders/42",
    ]);
  });

  it("distingue visuellement une entrée lue d'une non lue", () => {
    setData(
      [
        notification({ id: 1, readAt: null }),
        notification({ id: 2, readAt: "2026-08-01T16:00:00" }),
      ],
      1,
    );
    renderBell();
    openPanel();
    const [unread, read] = screen.getAllByRole("link");
    expect(unread.className).toContain("bg-primary/5");
    expect(read.className).toContain("opacity-70");
    // La distinction est aussi textuelle, pas seulement colorée.
    expect(within(unread).getByText("backoffice.notifications.stateUnread")).toBeInTheDocument();
    expect(within(read).getByText("backoffice.notifications.stateRead")).toBeInTheDocument();
  });

  it("ouvrir une entrée non lue la marque comme lue", () => {
    setData([notification({ id: 77, readAt: null })], 1);
    renderBell();
    openPanel();
    fireEvent.click(screen.getByRole("link"));
    expect(markStaffNotificationRead).toHaveBeenCalledWith(77);
  });

  it("ouvrir une entrée déjà lue ne renvoie pas d'appel de marquage", () => {
    setData([notification({ id: 77, readAt: "2026-08-01T16:00:00" })], 0);
    renderBell();
    openPanel();
    fireEvent.click(screen.getByRole("link"));
    expect(markStaffNotificationRead).not.toHaveBeenCalled();
  });

  it("« tout marquer comme lu » n'apparaît que s'il reste des non-lues", () => {
    setData([notification({ id: 1 })], 0);
    renderBell();
    openPanel();
    expect(screen.queryByText("backoffice.notifications.markAllRead")).not.toBeInTheDocument();
  });

  it("« tout marquer comme lu » appelle le service", () => {
    setData([notification({ id: 1 })], 2);
    renderBell();
    openPanel();
    fireEvent.click(screen.getByText("backoffice.notifications.markAllRead"));
    expect(markAllStaffNotificationsRead).toHaveBeenCalledTimes(1);
  });

  it("affiche un état vide explicite", () => {
    setData([], 0);
    renderBell();
    openPanel();
    expect(screen.getByText("backoffice.notifications.empty")).toBeInTheDocument();
    expect(screen.queryAllByRole("link")).toHaveLength(0);
  });

  it("les entrées sont des liens natifs (tabulation et activation par Entrée)", () => {
    setData([notification({ id: 1 })], 1);
    renderBell();
    openPanel();
    const link = screen.getByRole("link");
    expect(link.tagName).toBe("A");
    expect(link.getAttribute("tabindex")).not.toBe("-1");
  });

  it("se ferme sur Échap", () => {
    setData([notification({ id: 1 })], 1);
    renderBell();
    openPanel();
    expect(screen.getAllByRole("link")).toHaveLength(1);
    fireEvent.keyDown(document.activeElement ?? document.body, { key: "Escape", code: "Escape" });
    expect(screen.queryAllByRole("link")).toHaveLength(0);
  });

  it("affiche l'état de chargement puis l'état d'erreur", () => {
    useStaffNotifications.mockReturnValue({ data: undefined, isLoading: true, isError: false });
    const { unmount } = renderBell();
    openPanel();
    expect(screen.getByText("backoffice.notifications.loading")).toBeInTheDocument();
    unmount();

    useStaffNotifications.mockReturnValue({ data: undefined, isLoading: false, isError: true });
    renderBell();
    openPanel();
    expect(screen.getByText("backoffice.notifications.error")).toBeInTheDocument();
  });
});

describe("OrderNotificationsBell — section « Dernières commandes »", () => {
  it("affiche les deux en-têtes de section", () => {
    setData([], 0);
    setOrders([order({ id: 900 })]);
    renderBell();
    openPanel();
    expect(screen.getByText("backoffice.notifications.sectionNotifications")).toBeInTheDocument();
    expect(screen.getByText("backoffice.notifications.sectionRecentOrders")).toBeInTheDocument();
  });

  it("liste les 5 commandes actives les plus récentes, annulées exclues", () => {
    setData([], 0);
    setOrders([
      order({ id: 901, createdAt: "2026-08-01T09:00:00" }),
      order({ id: 902, createdAt: "2026-08-01T10:00:00" }),
      order({ id: 903, status: "CANCELLED", createdAt: "2026-08-01T11:00:00" }),
      order({ id: 904, createdAt: "2026-08-01T12:00:00" }),
      order({ id: 905, createdAt: "2026-08-01T13:00:00" }),
      order({ id: 906, createdAt: "2026-08-01T14:00:00" }),
      order({ id: 907, createdAt: "2026-08-01T15:00:00" }),
    ]);
    renderBell();
    openPanel();
    const hrefs = screen.getAllByRole("link").map((a) => a.getAttribute("href"));
    expect(hrefs).toEqual([
      "/backoffice/orders/907",
      "/backoffice/orders/906",
      "/backoffice/orders/905",
      "/backoffice/orders/904",
      "/backoffice/orders/902",
    ]);
    expect(hrefs).not.toContain("/backoffice/orders/903");
  });

  it("chaque ligne porte référence, date et badge de statut", () => {
    setData([], 0);
    setOrders([order({ id: 7, status: "READY", createdAt: "2026-08-01T15:54:00" })]);
    renderBell();
    openPanel();
    const row = screen.getByRole("link");
    expect(within(row).getByText("CMD-007")).toBeInTheDocument();
    expect(within(row).getByText("fulfillmentStatus.READY")).toBeInTheDocument();
  });

  it("cliquer une commande ne marque jamais rien comme lu", () => {
    setData([], 0);
    setOrders([order({ id: 900 })]);
    renderBell();
    openPanel();
    fireEvent.click(screen.getByRole("link"));
    expect(markStaffNotificationRead).not.toHaveBeenCalled();
    expect(markAllStaffNotificationsRead).not.toHaveBeenCalled();
  });

  it("la section commandes ne contribue pas à la pastille", () => {
    // 6 commandes actives, zéro notification non lue -> aucune pastille.
    setData([], 0);
    setOrders([901, 902, 903, 904, 905, 906].map((id) => order({ id })));
    renderBell();
    expect(screen.queryByText("6")).not.toBeInTheDocument();
    expect(screen.getByText("backoffice.notifications.unread:0")).toBeInTheDocument();
  });

  it("une commande annulée quitte la section 2 mais sa notification reste en section 1", () => {
    setData([notification({ id: 1, orderId: 903, orderReference: "CMD-903" })], 1);
    setOrders([order({ id: 903, status: "CANCELLED" })]);
    renderBell();
    openPanel();
    // Section 1 conserve la notification…
    expect(screen.getByText("CMD-903")).toBeInTheDocument();
    // …et la section 2 est vide (la seule commande était annulée).
    expect(screen.getByText("backoffice.notifications.ordersEmpty")).toBeInTheDocument();
  });
});

describe("OrderNotificationsBell — états vides des deux sections", () => {
  it("aucune notification et aucune commande : les deux sections annoncent leur vide", () => {
    setData([], 0);
    setOrders([]);
    renderBell();
    openPanel();
    expect(screen.getByText("backoffice.notifications.empty")).toBeInTheDocument();
    expect(screen.getByText("backoffice.notifications.ordersEmpty")).toBeInTheDocument();
    expect(screen.queryAllByRole("link")).toHaveLength(0);
  });

  it("aucune notification mais des commandes : seule la section 1 est vide", () => {
    setData([], 0);
    setOrders([order({ id: 901 }), order({ id: 902 })]);
    renderBell();
    openPanel();
    expect(screen.getByText("backoffice.notifications.empty")).toBeInTheDocument();
    expect(screen.queryByText("backoffice.notifications.ordersEmpty")).not.toBeInTheDocument();
    expect(screen.getAllByRole("link")).toHaveLength(2);
  });

  it("des notifications mais moins de 5 commandes : la section 2 n'est pas complétée", () => {
    setData([notification({ id: 1, orderId: 910 })], 1);
    setOrders([order({ id: 901 }), order({ id: 902 })]);
    renderBell();
    openPanel();
    // 1 notification + 2 commandes = 3 liens, sans ligne de remplissage.
    expect(screen.getAllByRole("link")).toHaveLength(3);
  });

  it("les entrées des deux sections sont des liens natifs (Tab puis Entrée)", () => {
    setData([notification({ id: 1, orderId: 910 })], 1);
    setOrders([order({ id: 901 })]);
    renderBell();
    openPanel();
    const links = screen.getAllByRole("link");
    expect(links).toHaveLength(2);
    for (const link of links) {
      expect(link.tagName).toBe("A");
      expect(link.getAttribute("tabindex")).not.toBe("-1");
    }
  });
});
