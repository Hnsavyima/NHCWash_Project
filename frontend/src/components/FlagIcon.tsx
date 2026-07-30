import { useId } from "react";

/**
 * Inline SVG flags for the site languages.
 *
 * Windows ships no emoji glyphs for regional-indicator pairs, so Chrome/Edge rendered
 * `🇫🇷 🇬🇧 🇳🇱 🇩🇪` as the bare letters "FR GB NL DE" while Firefox drew real flags.
 * These are plain `<rect>`/`<path>` shapes: identical in every browser, no font
 * dependency, no external request, no new package.
 *
 * Decorative only — `aria-hidden` lives here and the accessible name stays on the
 * surrounding button / menu item text.
 */

/** Language codes we ship a real flag for (`en` → UK, as the emoji set did). */
type FlagCountry = "fr" | "en" | "nl" | "de";

type FlagIconProps = {
  /** Site language code, e.g. `fr`, `EN`, `nl-BE`. Unknown codes fall back to a globe. */
  code: string;
  /** Extra classes on the `<svg>`; defaults to the 20×14 language-switcher size. */
  className?: string;
};

/** Three equal horizontal bands (NL, DE). */
function bands(top: string, middle: string, bottom: string) {
  return (
    <>
      <rect width="20" height="4.667" fill={top} />
      <rect y="4.667" width="20" height="4.666" fill={middle} />
      <rect y="9.333" width="20" height="4.667" fill={bottom} />
    </>
  );
}

const FLAGS: Record<FlagCountry, () => JSX.Element> = {
  // Three equal vertical bands.
  fr: () => (
    <>
      <rect width="20" height="14" fill="#FFFFFF" />
      <rect width="6.667" height="14" fill="#002395" />
      <rect x="13.333" width="6.667" height="14" fill="#ED2939" />
    </>
  ),
  // Union Jack, simplified: at 20×14 the saltire counterchange is sub-pixel, so the
  // diagonals are drawn centred (white under red) rather than offset.
  en: () => (
    <>
      <rect width="20" height="14" fill="#012169" />
      <path d="M0 0 L20 14 M20 0 L0 14" stroke="#FFFFFF" strokeWidth="3" />
      <path d="M0 0 L20 14 M20 0 L0 14" stroke="#C8102E" strokeWidth="1.4" />
      <path d="M10 0 V14 M0 7 H20" stroke="#FFFFFF" strokeWidth="4.4" />
      <path d="M10 0 V14 M0 7 H20" stroke="#C8102E" strokeWidth="2.6" />
    </>
  ),
  nl: () => bands("#AE1C28", "#FFFFFF", "#21468B"),
  de: () => bands("#000000", "#DD0000", "#FFCE00"),
};

/** Neutral placeholder for a language the backend activates that we have no flag for. */
function GlobeFlag() {
  return (
    <>
      <rect width="20" height="14" fill="#E8ECF2" />
      <circle cx="10" cy="7" r="4.4" fill="none" stroke="#5A6B85" strokeWidth="0.9" />
      <path d="M10 2.6 V11.4 M5.6 7 H14.4" stroke="#5A6B85" strokeWidth="0.9" />
      <path
        d="M10 2.6 C7.5 4.3 7.5 9.7 10 11.4 C12.5 9.7 12.5 4.3 10 2.6 Z"
        fill="none"
        stroke="#5A6B85"
        strokeWidth="0.9"
      />
    </>
  );
}

/** Normalizes `fr-BE`, `EN`, ` nl ` → `fr` / `en` / `nl`. */
function normalize(code: string | null | undefined): string {
  return (code ?? "").trim().split(/[-_]/)[0].toLowerCase();
}

const FlagIcon = ({ code, className = "h-3.5 w-5" }: FlagIconProps) => {
  // Unique per instance: several flags render at once (trigger + open dropdown) and a
  // shared `id` would break `url(#…)` references as items mount/unmount.
  const clipId = `nhcw-flag-${useId().replace(/:/g, "")}`;
  const key = normalize(code) as FlagCountry;
  const Shape = FLAGS[key] ?? GlobeFlag;

  return (
    <svg
      viewBox="0 0 20 14"
      className={`shrink-0 ${className}`}
      role="presentation"
      aria-hidden="true"
      focusable="false"
    >
      <defs>
        {/* Rounded corners via clip so the diagonal strokes never bleed past them. */}
        <clipPath id={clipId}>
          <rect width="20" height="14" rx="2" ry="2" />
        </clipPath>
      </defs>
      <g clipPath={`url(#${clipId})`}>
        <Shape />
        {/* Hairline border keeps the white bands legible on a white surface. */}
        <rect width="20" height="14" rx="2" ry="2" fill="none" stroke="rgba(0,0,0,0.18)" strokeWidth="1.4" />
      </g>
    </svg>
  );
};

export default FlagIcon;
