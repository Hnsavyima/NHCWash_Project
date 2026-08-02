import { describe, it, expect } from "vitest";
import {
  RECENT_ORDERS_LIMIT,
  notificationBadgeLabel,
  recentActiveOrders,
} from "./orderNotifications";
import type { OrderDto, OrderItemDto } from "@/types";

const item = (name: string): OrderItemDto => ({
  serviceName: name,
  resolvedServiceName: name,
  quantity: 1,
  unitPrice: 10,
});

const order = (over: Partial<OrderDto>): OrderDto => ({
  id: over.id ?? 1,
  status: over.status ?? "PENDING",
  totalPrice: over.totalPrice ?? 10,
  createdAt: over.createdAt ?? "2026-05-07T10:00:00",
  instructions: null,
  items: over.items ?? [item("Repassage")],
  paymentStatus: over.paymentStatus ?? "PENDING",
  ...over,
});

describe("notificationBadgeLabel", () => {
  it("affiche le nombre exact jusqu'à 99", () => {
    expect(notificationBadgeLabel(1)).toBe("1");
    expect(notificationBadgeLabel(99)).toBe("99");
  });

  it("affiche « 99+ » au-delà", () => {
    expect(notificationBadgeLabel(100)).toBe("99+");
    expect(notificationBadgeLabel(1234)).toBe("99+");
  });
});

describe("recentActiveOrders", () => {
  const orders: OrderDto[] = [
    order({ id: 1, status: "PENDING", createdAt: "2026-05-20T08:00:00" }),
    order({ id: 2, status: "RECEIVED", createdAt: "2026-05-20T09:00:00" }),
    order({ id: 3, status: "PROCESSING", createdAt: "2026-05-20T10:00:00" }),
    order({ id: 4, status: "READY", createdAt: "2026-05-20T11:00:00" }),
    order({ id: 5, status: "DELIVERED", createdAt: "2026-05-20T12:00:00" }),
    order({ id: 6, status: "CANCELLED", createdAt: "2026-05-20T13:00:00" }),
    order({ id: 7, status: "PAID", createdAt: "2026-05-20T14:00:00" }),
  ];

  it("exclut les commandes annulées", () => {
    const ids = recentActiveOrders(orders, 10).map((o) => o.id);
    expect(ids).not.toContain(6);
  });

  it("tolère la casse et les accents du statut annulé", () => {
    const ids = recentActiveOrders([order({ id: 99, status: "cancelled" })], 10).map((o) => o.id);
    expect(ids).toEqual([]);
  });

  it("garde les livrées : seules les annulées sortent", () => {
    expect(recentActiveOrders(orders, 10).map((o) => o.id)).toContain(5);
  });

  it("renvoie les plus récentes d'abord, plafonnées à 5", () => {
    expect(recentActiveOrders(orders).map((o) => o.id)).toEqual([7, 5, 4, 3, 2]);
  });

  it("plafonne par défaut à RECENT_ORDERS_LIMIT", () => {
    expect(recentActiveOrders(orders)).toHaveLength(RECENT_ORDERS_LIMIT);
  });

  it("renvoie moins de 5 entrées quand il y a moins de 5 commandes actives", () => {
    const few = [orders[0], orders[5]]; // une active + une annulée
    expect(recentActiveOrders(few).map((o) => o.id)).toEqual([1]);
  });

  it("renvoie une liste vide quand tout est annulé", () => {
    expect(recentActiveOrders([order({ id: 1, status: "CANCELLED" })])).toEqual([]);
  });

  it("classe une commande sans date en dernier sans l'écarter", () => {
    const withNull = [order({ id: 42, createdAt: null }), orders[0], orders[1]];
    const ids = recentActiveOrders(withNull).map((o) => o.id);
    expect(ids).toHaveLength(3);
    expect(ids[ids.length - 1]).toBe(42);
  });

  it("ne modifie pas le tableau reçu", () => {
    const input = [...orders];
    recentActiveOrders(input);
    expect(input.map((o) => o.id)).toEqual(orders.map((o) => o.id));
  });
});
