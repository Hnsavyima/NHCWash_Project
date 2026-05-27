import { render } from "@testing-library/react";
import { describe, it, expect, beforeEach } from "vitest";
import "@/i18n";
import { PageSeo } from "./PageSeo";

describe("PageSeo", () => {
  beforeEach(() => {
    document.head.querySelectorAll('meta[data-nhcwash-seo="1"]').forEach((n) => n.remove());
  });

  it("writes document.title and managed meta tags into document.head", () => {
    const { unmount } = render(
      <PageSeo titleKey="seo.landing.title" descriptionKey="seo.landing.description" />
    );

    expect(document.title.length).toBeGreaterThan(0);
    expect(document.title).toContain("NHCWash");

    const managed = document.head.querySelectorAll('meta[data-nhcwash-seo="1"]');
    expect(managed.length).toBe(7);

    const desc = document.head.querySelector('meta[data-nhcwash-seo="1"][name="description"]');
    expect(desc?.getAttribute("content")).toBeTruthy();

    const ogTitle = document.head.querySelector('meta[data-nhcwash-seo="1"][property="og:title"]');
    expect(ogTitle?.getAttribute("content")).toBe(document.title);

    unmount();

    expect(document.head.querySelectorAll('meta[data-nhcwash-seo="1"]').length).toBe(0);
  });
});
