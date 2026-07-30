import { render } from "@testing-library/react";
import { describe, it, expect } from "vitest";
import FlagIcon from "./FlagIcon";

/** Fills of the shapes drawn inside the clipped group, in document order. */
function fills(container: HTMLElement): string[] {
  return Array.from(container.querySelectorAll("g > rect, g > path, g > circle"))
    .map((n) => n.getAttribute("fill"))
    .filter((f): f is string => !!f && f !== "none");
}

describe("FlagIcon", () => {
  it("draws the four site flags as SVG shapes, not emoji text", () => {
    const { container } = render(
      <>
        <FlagIcon code="fr" />
        <FlagIcon code="en" />
        <FlagIcon code="nl" />
        <FlagIcon code="de" />
      </>
    );

    expect(container.querySelectorAll("svg")).toHaveLength(4);
    // No regional-indicator pairs left anywhere — that is what Windows fails to render.
    expect(container.textContent).toBe("");
    expect(container.innerHTML).not.toMatch(/[\u{1F1E6}-\u{1F1FF}]/u);
  });

  it("uses the right national colours per language code", () => {
    const fr = render(<FlagIcon code="fr" />);
    expect(fills(fr.container)).toEqual(expect.arrayContaining(["#002395", "#ED2939"]));

    const de = render(<FlagIcon code="de" />);
    expect(fills(de.container)).toEqual(["#000000", "#DD0000", "#FFCE00"]);

    const nl = render(<FlagIcon code="nl" />);
    expect(fills(nl.container)).toEqual(["#AE1C28", "#FFFFFF", "#21468B"]);

    const en = render(<FlagIcon code="en" />);
    expect(fills(en.container)).toEqual(expect.arrayContaining(["#012169"]));
  });

  it("normalizes case and region subtags", () => {
    const upper = render(<FlagIcon code="NL" />).container.innerHTML;
    const region = render(<FlagIcon code="nl-BE" />).container.innerHTML;
    // Same shapes (only the generated clip id differs).
    expect(upper.replace(/nhcw-flag-\w+/g, "id")).toBe(region.replace(/nhcw-flag-\w+/g, "id"));
  });

  it("falls back to a neutral globe for an unknown language", () => {
    const { container } = render(<FlagIcon code="es" />);
    expect(container.querySelector("circle")).not.toBeNull();
    expect(fills(container)).toEqual(["#E8ECF2"]);
  });

  it("is decorative: hidden from assistive tech and not focusable", () => {
    const { container } = render(<FlagIcon code="fr" />);
    const svg = container.querySelector("svg")!;
    expect(svg.getAttribute("aria-hidden")).toBe("true");
    expect(svg.getAttribute("focusable")).toBe("false");
  });

  it("gives every instance its own clip id so simultaneous flags keep their corners", () => {
    const { container } = render(
      <>
        <FlagIcon code="fr" />
        <FlagIcon code="fr" />
      </>
    );
    const ids = Array.from(container.querySelectorAll("clipPath")).map((n) => n.id);
    expect(ids).toHaveLength(2);
    expect(new Set(ids).size).toBe(2);
  });
});
