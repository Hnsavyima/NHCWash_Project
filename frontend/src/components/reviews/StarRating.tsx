import { useState } from "react";
import { Star } from "lucide-react";
import { useTranslation } from "react-i18next";

type StarRatingProps = {
  value: number;
  /** Provide to make it an interactive input; omit for read-only display. */
  onChange?: (value: number) => void;
  size?: number;
  className?: string;
  /** Accessible group label (e.g. "Votre note"). */
  label?: string;
};

/**
 * Star rating — read-only display or an accessible 1–5 input (radiogroup, arrow-key navigation,
 * per-star aria-labels). Filled stars use amber; empty stars are muted.
 */
export function StarRating({ value, onChange, size = 20, className, label }: StarRatingProps) {
  const { t } = useTranslation();
  const [hover, setHover] = useState(0);
  const readonly = !onChange;
  const shown = hover || value;
  const style = { width: size, height: size };

  if (readonly) {
    return (
      <span
        className={`inline-flex items-center gap-0.5 ${className ?? ""}`}
        role="img"
        aria-label={t("reviews.ratingOf", { value, defaultValue: "{{value}} sur 5" })}
      >
        {[1, 2, 3, 4, 5].map((n) => (
          <Star
            key={n}
            aria-hidden
            style={style}
            className={n <= value ? "fill-amber-400 text-amber-400" : "text-muted-foreground/40"}
          />
        ))}
      </span>
    );
  }

  return (
    <div role="radiogroup" aria-label={label ?? t("reviews.yourRating")} className={`inline-flex items-center gap-1 ${className ?? ""}`}>
      {[1, 2, 3, 4, 5].map((n) => (
        <button
          key={n}
          type="button"
          role="radio"
          aria-checked={value === n}
          aria-label={t("reviews.starsCount", { count: n, defaultValue: "{{count}} étoiles" })}
          tabIndex={value === n || (value === 0 && n === 1) ? 0 : -1}
          onClick={() => onChange!(n)}
          onMouseEnter={() => setHover(n)}
          onMouseLeave={() => setHover(0)}
          onKeyDown={(e) => {
            if (e.key === "ArrowRight" || e.key === "ArrowUp") {
              e.preventDefault();
              onChange!(Math.min(5, (value || 0) + 1));
            } else if (e.key === "ArrowLeft" || e.key === "ArrowDown") {
              e.preventDefault();
              onChange!(Math.max(1, (value || 1) - 1));
            }
          }}
          className="rounded p-0.5 transition-transform hover:scale-110 focus:outline-none focus-visible:ring-2 focus-visible:ring-primary"
        >
          <Star
            aria-hidden
            style={style}
            className={n <= shown ? "fill-amber-400 text-amber-400" : "text-muted-foreground/40"}
          />
        </button>
      ))}
    </div>
  );
}
