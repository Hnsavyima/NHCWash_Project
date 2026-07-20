import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import { describe, it, expect, vi, beforeEach } from "vitest";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter, Routes, Route } from "react-router-dom";
import "@/i18n";

// Keep the layout a passthrough so the test targets the checkout step, not the dashboard chrome.
vi.mock("@/components/layouts/ClientLayout", () => ({
  default: ({ children }: { children: React.ReactNode }) => <div>{children}</div>,
}));
vi.mock("@/services/services", () => ({ getServices: vi.fn(async () => []) }));
vi.mock("@/services/addresses", () => ({ getAddresses: vi.fn(async () => []), createAddress: vi.fn() }));
vi.mock("@/services/timeslots", () => ({ getTimeSlots: vi.fn(async () => []) }));
vi.mock("@/services/orders", () => ({ createOrder: vi.fn() }));
vi.mock("@/services/payments", () => ({ createCheckoutSession: vi.fn() }));
vi.mock("@/services/appointments", () => ({ bookAppointment: vi.fn() }));
vi.mock("@/components/ui/sonner", () => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock("@/hooks/usePublicGlobalSettings", () => ({
  usePublicGlobalSettings: () => ({ data: { companyName: "NHCWash", address: "Avenue Dailly 111, 1030 Schaerbeek, Belgique" } }),
}));

import NewOrderPage from "./NewOrderPage";

function renderAtCheckout() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={["/dashboard/new-order?step=4"]}>
        <Routes>
          <Route path="/dashboard/new-order" element={<NewOrderPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

// The pay/confirm button is the one whose label carries the total ("… · 0.00 €").
const payButton = () => screen.getAllByRole("button").find((b) => /€/.test(b.textContent ?? ""));

describe("NewOrderPage — withdrawal-consent gating", () => {
  beforeEach(() => vi.clearAllMocks());

  it("keeps the payment button disabled until the withdrawal-consent box is checked", async () => {
    renderAtCheckout();

    // Wait for the checkout step to render its consent checkbox.
    const checkbox = await screen.findByRole("checkbox");

    expect(payButton()).toBeDisabled();

    fireEvent.click(checkbox);

    await waitFor(() => expect(payButton()).toBeEnabled());
  });
});
