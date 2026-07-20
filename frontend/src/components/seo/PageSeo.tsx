import { useLayoutEffect, useMemo } from "react";
import { useTranslation } from "react-i18next";

type PageSeoProps = {
  titleKey: string;
  descriptionKey: string;
};

const OG_IMAGE_PATH = "/og-image.svg";
/** Marks nodes this component owns so we can remove them on update / unmount. */
const SEO_MARKER = "data-nhcwash-seo";

function appendManagedMeta(head: HTMLHeadElement, attributes: Record<string, string>): HTMLMetaElement {
  const el = document.createElement("meta");
  el.setAttribute(SEO_MARKER, "1");
  for (const [name, value] of Object.entries(attributes)) {
    el.setAttribute(name, value);
  }
  head.appendChild(el);
  return el;
}

function appendManagedLink(head: HTMLHeadElement, attributes: Record<string, string>): HTMLLinkElement {
  const el = document.createElement("link");
  el.setAttribute(SEO_MARKER, "1");
  for (const [name, value] of Object.entries(attributes)) {
    el.setAttribute(name, value);
  }
  head.appendChild(el);
  return el;
}

/**
 * Synchronous SEO: writes {@code document.title} and managed {@code <meta>} tags into
 * {@code document.head}. This avoids {@code react-helmet-async}, which depends on a single React
 * reconciler + context chain; when that breaks, tags never reach the real document head.
 */
export function PageSeo({ titleKey, descriptionKey }: PageSeoProps) {
  const { t } = useTranslation();
  const title = t(titleKey);
  const description = t(descriptionKey);
  const ogImage = useMemo(() => {
    if (typeof window === "undefined") {
      return OG_IMAGE_PATH;
    }
    return `${window.location.origin}${OG_IMAGE_PATH}`;
  }, []);

  useLayoutEffect(() => {
    if (typeof document === "undefined") {
      return;
    }
    const head = document.head;
    if (!head) {
      return;
    }

    const created: Array<HTMLMetaElement | HTMLLinkElement> = [];

    // Canonical URL / og:url computed from the live location — no hardcoded domain, so it is
    // correct in development and automatically correct once deployed under the real domain.
    const canonicalUrl =
      typeof window === "undefined"
        ? ""
        : `${window.location.origin}${window.location.pathname}`;

    document.title = title;

    created.push(appendManagedMeta(head, { name: "description", content: description }));
    created.push(appendManagedMeta(head, { property: "og:title", content: title }));
    created.push(appendManagedMeta(head, { property: "og:description", content: description }));
    created.push(appendManagedMeta(head, { property: "og:image", content: ogImage }));
    if (canonicalUrl) {
      created.push(appendManagedLink(head, { rel: "canonical", href: canonicalUrl }));
      created.push(appendManagedMeta(head, { property: "og:url", content: canonicalUrl }));
    }
    created.push(appendManagedMeta(head, { name: "twitter:title", content: title }));
    created.push(appendManagedMeta(head, { name: "twitter:description", content: description }));
    created.push(appendManagedMeta(head, { name: "twitter:image", content: ogImage }));

    return () => {
      created.forEach((node) => {
        if (node.parentNode) {
          node.parentNode.removeChild(node);
        }
      });
    };
  }, [title, description, ogImage, titleKey, descriptionKey]);

  return null;
}
