import { render, screen, fireEvent } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { SlotCalendar } from "./SlotCalendar";
import { parseLocalDateKey, toLocalDateKey } from "@/utils/mockTimeSlots";

// "Today" is fixed to Wed 2026-03-25 so the tested day numbers (20/26/27) are unique in the
// March grid (labels ≥12 don't collide with the April outside-month cells) and past/future is
// deterministic.
beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(new Date(2026, 2, 25, 12, 0, 0));
});
afterEach(() => {
  vi.useRealTimers();
});

function renderCalendar(overrides?: Partial<Parameters<typeof SlotCalendar>[0]>) {
  const onSelectDate = vi.fn();
  render(
    <SlotCalendar
      locale="en-GB"
      enabledDateKeys={new Set(["2026-03-26"])}
      selectedDateKey={null}
      onSelectDate={onSelectDate}
      prevLabel="Previous month"
      nextLabel="Next month"
      {...overrides}
    />,
  );
  return { onSelectDate };
}

describe("date-key helpers", () => {
  it("round-trips a local date key", () => {
    const key = "2026-03-12";
    expect(toLocalDateKey(parseLocalDateKey(key))).toBe(key);
  });
});

describe("SlotCalendar", () => {
  it("makes a day with an available slot clickable and reports its date key", () => {
    const { onSelectDate } = renderCalendar();
    const day26 = screen.getByRole("button", { name: "26" });
    expect(day26).not.toBeDisabled();
    fireEvent.click(day26);
    expect(onSelectDate).toHaveBeenCalledTimes(1);
    expect(onSelectDate).toHaveBeenCalledWith("2026-03-26");
  });

  it("disables and ignores clicks on days with no available slot", () => {
    const { onSelectDate } = renderCalendar();
    const day27 = screen.getByRole("button", { name: "27" }); // in month, future, but not in enabled set
    expect(day27).toBeDisabled();
    fireEvent.click(day27);
    expect(onSelectDate).not.toHaveBeenCalled();
  });

  it("disables past dates", () => {
    const { onSelectDate } = renderCalendar();
    const day20 = screen.getByRole("button", { name: "20" }); // 2026-03-20 is before today
    expect(day20).toBeDisabled();
    fireEvent.click(day20);
    expect(onSelectDate).not.toHaveBeenCalled();
  });

  it("marks the selected day via aria-pressed", () => {
    renderCalendar({ selectedDateKey: "2026-03-26" });
    expect(screen.getByRole("button", { name: "26" })).toHaveAttribute("aria-pressed", "true");
  });
});
