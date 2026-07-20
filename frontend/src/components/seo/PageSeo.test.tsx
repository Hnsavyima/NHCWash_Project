import { render } from "@testing-library/react";
import { describe, it, expect, beforeEach } from "vitest";
import "@/i18n";
import { PageSeo } from "./PageSeo";

describe("PageSeo", () => {
  beforeEach(() => {
    document.head.querySelectorAll('[data-nhcwash-seo="1"]').forEach((n) => n.remove());
  });

  it("writes document.title and managed meta tags into document.head", () => {
    const { unmount } = render(
      <PageSeo titleKey="seo.landing.title" descriptionKey="seo.landing.description" />
    );

    expect(document.title.length).toBeGreaterThan(0);
    expect(document.title).toContain("NHCWash");

    const managed = document.head.querySelectorAll('meta[data-nhcwash-seo="1"]');
    expect(managed.length).toBe(8);

    const desc = document.head.querySelector('meta[data-nhcwash-seo="1"][name="description"]');
    expect(desc?.getAttribute("content")).toBeTruthy();

    const ogTitle = document.head.querySelector('meta[data-nhcwash-seo="1"][property="og:title"]');
    expect(ogTitle?.getAttribute("content")).toBe(document.title);

    const canonical = document.head.querySelector('link[data-nhcwash-seo="1"][rel="canonical"]');
    const expectedUrl = `${window.location.origin}${window.location.pathname}`;
    expect(canonical?.getAttribute("href")).toBe(expectedUrl);

    const ogUrl = document.head.querySelector('meta[data-nhcwash-seo="1"][property="og:url"]');
    expect(ogUrl?.getAttribute("content")).toBe(expectedUrl);

    unmount();

    expect(document.head.querySelectorAll('[data-nhcwash-seo="1"]').length).toBe(0);
  });
});
