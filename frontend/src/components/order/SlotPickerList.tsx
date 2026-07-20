import { Calendar } from "lucide-react";
import type { TimeSlotDto } from "@/types";
import { formatSlotTimeRange } from "@/utils/mockTimeSlots";

/** A slot is bookable only while it still has remaining capacity. Mirrors the backend 409 guard. */
export function isSlotFull(slot: TimeSlotDto): boolean {
  return slot.remainingCapacity != null && slot.remainingCapacity <= 0;
}

interface SlotPickerListProps {
  slots: TimeSlotDto[];
  selectedSlotId: number | null;
  onSelect: (slot: TimeSlotDto) => void;
  locale: string;
  /** Label shown on a full slot (e.g. "Complet"). */
  fullLabel: string;
  /** Tooltip for a full slot. */
  fullTitle: string;
  /**
   * Extra per-slot gating on top of capacity (e.g. the delivery "48h after pickup" rule).
   * Return a reason string to disable the slot, or null when the slot passes.
   */
  extraDisabledReason?: (slot: TimeSlotDto) => string | null;
}

/**
 * Renders the bookable time slots of a single day. A slot that has reached capacity (or fails an
 * {@link SlotPickerListProps.extraDisabledReason} rule) is greyed out and non-clickable, so a full
 * slot can never be selected — the server-side 409 stays only as a race-condition safety net.
 */
export function SlotPickerList({
  slots,
  selectedSlotId,
  onSelect,
  locale,
  fullLabel,
  fullTitle,
  extraDisabledReason,
}: SlotPickerListProps) {
  return (
    <div className="flex flex-wrap gap-2">
      {slots.map((slot) => {
        const full = isSlotFull(slot);
        const extraReason = !full && extraDisabledReason ? extraDisabledReason(slot) : null;
        const disabled = full || extraReason != null;
        const selected = selectedSlotId === slot.id;
        return (
          <button
            key={slot.id}
            type="button"
            disabled={disabled}
            aria-disabled={disabled}
            title={full ? fullTitle : extraReason ?? undefined}
            onClick={() => {
              if (!disabled) onSelect(slot);
            }}
            className={`inline-flex items-center gap-2 rounded-lg border-2 px-3 py-2 text-sm font-medium transition-all ${
              disabled
                ? "cursor-not-allowed border-border/60 bg-muted/40 text-muted-foreground opacity-60"
                : selected
                  ? "border-primary bg-primary/10 text-primary shadow-sm"
                  : "border-border text-foreground hover:border-primary/40"
            }`}
          >
            <Calendar className="h-4 w-4 shrink-0 opacity-70" />
            {formatSlotTimeRange(slot.startAt, slot.endAt, locale)}
            {full ? <span className="text-xs font-semibold uppercase">· {fullLabel}</span> : null}
          </button>
        );
      })}
    </div>
  );
}

export default SlotPickerList;
