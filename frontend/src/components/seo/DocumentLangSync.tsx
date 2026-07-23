import { useLayoutEffect } from "react";
import { useTranslation } from "react-i18next";

const SUPPORTED = new Set(["fr", "en", "nl", "de"]);

/**
 * Keeps {@code document.documentElement.lang} in sync with the active i18n language.
 */
export function DocumentLangSync() {
  const { i18n } = useTranslation();
  const raw = (i18n.resolvedLanguage || i18n.language || "fr").toLowerCase();
  const base = raw.split("-")[0] ?? "fr";
  const htmlLang = SUPPORTED.has(base) ? base : "fr";

  useLayoutEffect(() => {
    if (typeof document === "undefined") {
      return;
    }
    document.documentElement.lang = htmlLang;
  }, [htmlLang]);

  return null;
}
