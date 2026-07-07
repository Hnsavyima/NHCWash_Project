import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { Button } from "@/components/ui/button";

const CONSENT_KEY = "nhcwash_cookie_consent";

/**
 * Lightweight GDPR cookie/local-storage consent banner (N5). Shown once until the user acknowledges;
 * the choice is persisted in localStorage. The app only uses functional storage (auth token), so this
 * is an informed-consent notice with a link to the privacy policy.
 */
export function CookieConsent() {
  const { t } = useTranslation();
  const [visible, setVisible] = useState(false);

  useEffect(() => {
    try {
      setVisible(localStorage.getItem(CONSENT_KEY) == null);
    } catch {
      setVisible(false);
    }
  }, []);

  const accept = () => {
    try {
      localStorage.setItem(CONSENT_KEY, new Date().toISOString());
    } catch {
      /* storage unavailable — hide anyway */
    }
    setVisible(false);
  };

  if (!visible) return null;

  return (
    <div
      role="dialog"
      aria-live="polite"
      aria-label={t("cookies.title", { defaultValue: "Consentement aux cookies" })}
      className="fixed inset-x-0 bottom-0 z-50 border-t border-border bg-card/95 p-4 shadow-lg backdrop-blur supports-[backdrop-filter]:bg-card/80"
    >
      <div className="mx-auto flex max-w-5xl flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <p className="text-sm text-muted-foreground">
          {t("cookies.message", {
            defaultValue:
              "Ce site utilise uniquement des cookies et un stockage local nécessaires à son fonctionnement (session de connexion). Aucun traceur publicitaire.",
          })}{" "}
          <Link
            to="/politique-confidentialite"
            className="font-medium text-primary underline underline-offset-2 hover:opacity-80"
          >
            {t("cookies.learnMore", { defaultValue: "En savoir plus" })}
          </Link>
        </p>
        <Button type="button" className="shrink-0 sm:w-auto" onClick={accept}>
          {t("cookies.accept", { defaultValue: "J'ai compris" })}
        </Button>
      </div>
    </div>
  );
}
