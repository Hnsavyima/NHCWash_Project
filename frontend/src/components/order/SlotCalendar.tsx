import { useMemo, useState } from "react";
import { ChevronLeft, ChevronRight } from "lucide-react";
import { parseLocalDateKey, toLocalDateKey } from "@/utils/mockTimeSlots";

type SlotCalendarProps = {
  /** Intl locale string (e.g. "fr-BE") for month title and weekday headers. */
  locale: string;
  /** Local `YYYY-MM-DD` keys that have at least one available slot → clickable days. */
  enabledDateKeys: Set<string>;
  /** Currently selected day key, or null. */
  selectedDateKey: string | null;
  onSelectDate: (dateKey: string) => void;
  /** aria-label for the previous-month button. */
  prevLabel: string;
  /** aria-label for the next-month button. */
  nextLabel: string;
  className?: string;
};

function startOfMonth(d: Date): Date {
  return new Date(d.getFullYear(), d.getMonth(), 1);
}

function addMonths(d: Date, delta: number): Date {
  return new Date(d.getFullYear(), d.getMonth() + delta, 1);
}

function startOfToday(): Date {
  const t = new Date();
  t.setHours(0, 0, 0, 0);
  return t;
}

export function SlotCalendar({
  locale,
  enabledDateKeys,
  selectedDateKey,
  onSelectDate,
  prevLabel,
  nextLabel,
  className,
}: SlotCalendarProps) {
  const today = startOfToday();
  const currentMonth = startOfMonth(today);

  // Earliest enabled day drives the initial visible month (so available days show immediately).
  const earliestEnabledMonth = useMemo(() => {
    if (enabledDateKeys.size === 0) return null;
    const min = [...enabledDateKeys].sort()[0];
    return startOfMonth(parseLocalDateKey(min));
  }, [enabledDateKeys]);

  // Uncontrolled until the user navigates; before that we derive the "best" month each render.
  const [navMonth, setNavMonth] = useState<Date | null>(null);
  const derivedMonth = selectedDateKey
    ? startOfMonth(parseLocalDateKey(selectedDateKey))
    : earliestEnabledMonth ?? currentMonth;
  const viewMonth = navMonth ?? derivedMonth;

  const weekdayLabels = useMemo(() => {
    // Sunday-first (Su–Sa). 2023-01-01 is a Sunday.
    const fmt = new Intl.DateTimeFormat(locale, { weekday: "short" });
    return Array.from({ length: 7 }, (_, i) => {
      const d = new Date(2023, 0, 1 + i);
      const s = fmt.format(d);
      return s.charAt(0).toUpperCase() + s.slice(1);
    });
  }, [locale]);

  const monthTitle = useMemo(() => {
    const s = new Intl.DateTimeFormat(locale, { month: "long", year: "numeric" }).format(viewMonth);
    return s.charAt(0).toUpperCase() + s.slice(1);
  }, [locale, viewMonth]);

  // 6 weeks × 7 days grid, starting on the Sunday on/before the 1st.
  const cells = useMemo(() => {
    const first = startOfMonth(viewMonth);
    const gridStart = new Date(first);
    gridStart.setDate(first.getDate() - first.getDay()); // back up to Sunday
    return Array.from({ length: 42 }, (_, i) => {
      const date = new Date(gridStart.getFullYear(), gridStart.getMonth(), gridStart.getDate() + i);
      return { date, key: toLocalDateKey(date) };
    });
  }, [viewMonth]);

  const canGoPrev = startOfMonth(viewMonth) > currentMonth;

  return (
    <div className={`w-full max-w-sm rounded-xl border border-border bg-card p-4 shadow-card ${className ?? ""}`}>
      <div className="mb-3 flex items-center justify-between">
        <button
          type="button"
          aria-label={prevLabel}
          disabled={!canGoPrev}
          onClick={() => setNavMonth(addMonths(viewMonth, -1))}
          className="inline-flex h-8 w-8 items-center justify-center rounded-md border border-border text-foreground transition-colors hover:bg-muted disabled:cursor-not-allowed disabled:opacity-40"
        >
          <ChevronLeft className="h-4 w-4" />
        </button>
        <span className="text-sm font-semibold text-foreground">{monthTitle}</span>
        <button
          type="button"
          aria-label={nextLabel}
          onClick={() => setNavMonth(addMonths(viewMonth, 1))}
          className="inline-flex h-8 w-8 items-center justify-center rounded-md border border-border text-foreground transition-colors hover:bg-muted"
        >
          <ChevronRight className="h-4 w-4" />
        </button>
      </div>

      <div className="mb-1 grid grid-cols-7 gap-1">
        {weekdayLabels.map((w, i) => (
          <div key={i} className="py-1 text-center text-xs font-medium text-muted-foreground">
            {w}
          </div>
        ))}
      </div>

      <div className="grid grid-cols-7 gap-1">
        {cells.map(({ date, key }) => {
          const inMonth = date.getMonth() === viewMonth.getMonth();
          const isPast = date < today;
          const enabled = inMonth && !isPast && enabledDateKeys.has(key);
          const selected = key === selectedDateKey;
          const isToday = key === toLocalDateKey(today);

          return (
            <button
              key={key}
              type="button"
              disabled={!enabled}
              aria-pressed={selected}
              onClick={() => enabled && onSelectDate(key)}
              className={`flex h-9 items-center justify-center rounded-md text-sm transition-colors ${
                !inMonth
                  ? "text-muted-foreground/30"
                  : selected
                    ? "bg-primary font-semibold text-primary-foreground"
                    : enabled
                      ? `border border-transparent text-foreground hover:border-primary/40 hover:bg-primary/5 ${
                          isToday ? "font-semibold text-primary" : ""
                        }`
                      : "cursor-not-allowed text-muted-foreground/40"
              }`}
            >
              {date.getDate()}
            </button>
          );
        })}
      </div>
    </div>
  );
}
