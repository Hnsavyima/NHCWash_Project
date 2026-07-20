import { render, screen, fireEvent } from "@testing-library/react";
import { describe, it, expect, vi } from "vitest";
import { SlotPickerList, isSlotFull } from "./SlotPickerList";
import type { TimeSlotDto } from "@/types";

function slot(id: number, remaining: number | null): TimeSlotDto {
  return {
    id,
    slotType: "PICKUP",
    startAt: "2026-03-26T09:00:00",
    endAt: "2026-03-26T11:00:00",
    capacityMax: 8,
    remainingCapacity: remaining,
  };
}

describe("SlotPickerList", () => {
  it("isSlotFull is true only when remainingCapacity is 0 or less", () => {
    expect(isSlotFull(slot(1, 0))).toBe(true);
    expect(isSlotFull(slot(1, 3))).toBe(false);
    expect(isSlotFull(slot(1, null))).toBe(false);
  });

  it("renders a full slot disabled and does not select it on click", () => {
    const onSelect = vi.fn();
    render(
      <SlotPickerList
        slots={[slot(1, 0), slot(2, 4)]}
        selectedSlotId={null}
        onSelect={onSelect}
        locale="fr-FR"
        fullLabel="Complet"
        fullTitle="Ce créneau est complet"
      />
    );

    const buttons = screen.getAllByRole("button");
    const fullButton = buttons[0];
    const availableButton = buttons[1];

    expect(fullButton).toBeDisabled();
    expect(fullButton).toHaveTextContent("Complet");
    fireEvent.click(fullButton);
    expect(onSelect).not.toHaveBeenCalled();

    expect(availableButton).toBeEnabled();
    fireEvent.click(availableButton);
    expect(onSelect).toHaveBeenCalledTimes(1);
    expect(onSelect).toHaveBeenCalledWith(expect.objectContaining({ id: 2 }));
  });

  it("disables a slot flagged by extraDisabledReason even when it has capacity", () => {
    const onSelect = vi.fn();
    render(
      <SlotPickerList
        slots={[slot(5, 4)]}
        selectedSlotId={null}
        onSelect={onSelect}
        locale="fr-FR"
        fullLabel="Complet"
        fullTitle="Complet"
        extraDisabledReason={() => "Trop tôt"}
      />
    );

    const button = screen.getByRole("button");
    expect(button).toBeDisabled();
    fireEvent.click(button);
    expect(onSelect).not.toHaveBeenCalled();
  });
});
