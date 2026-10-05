import { Link } from "react-router-dom";
import { Droplets, Phone, Mail, MapPin } from "lucide-react";
import { useTranslation } from "react-i18next";
import { CompanyBrandName } from "@/components/CompanyBrandName";
import { usePublicGlobalSettings } from "@/hooks/usePublicGlobalSettings";
import { siteLegalInterpolation } from "@/lib/siteLegalInterpolation";
import { openingHoursDisplayText } from "@/lib/openingHours";
import { CONSENT_KEY, COOKIE_CONSENT_REOPEN_EVENT } from "@/components/CookieConsent";

/**
 * Pied de page public partagé (marque, navigation, liens légaux, contact).
 *
 * Extrait tel quel de LandingPage, où il était inliné : les pages légales n'avaient donc aucun
 * lien vers les autres pages légales. Le composant lit lui-même usePublicGlobalSettings (hook
 * react-query) plutôt que de recevoir des props — la clé de cache étant partagée, l'utiliser
 * depuis plusieurs pages ne déclenche pas de requête supplémentaire.
 */
export function Footer() {
  const { t, i18n } = useTranslation();
  const { data: site } = usePublicGlobalSettings();
  const legal = siteLegalInterpolation(site);
  // Jamais la valeur brute : la colonne peut contenir un document JSON (voir lib/openingHours).
  const openingHours = openingHoursDisplayText(
    site?.openingHoursDescription,
    i18n.language,
    t("landing.openingHoursClosed"),
  );

  const reopenCookieConsent = () => {
    try {
      localStorage.removeItem(CONSENT_KEY);
    } catch {
      /* storage unavailable — reopen anyway */
    }
    window.dispatchEvent(new Event(COOKIE_CONSENT_REOPEN_EVENT));
  };

  return (
    <footer className="border-t border-border bg-card py-12">
      <div className="container mx-auto px-4">
        <div className="grid gap-8 md:grid-cols-4">
          <div>
            <div className="flex items-center gap-2">
              <div className="flex h-8 w-8 items-center justify-center rounded-lg gradient-hero">
                <Droplets className="h-4 w-4 text-primary-foreground" />
              </div>
              <CompanyBrandName className="font-display text-lg font-bold text-foreground" />
            </div>
            <p className="mt-3 text-sm text-muted-foreground">{t('landing.footerTagline')}</p>
          </div>
          <div>
            <h4 className="font-display text-sm font-semibold text-foreground">{t('landing.navigation')}</h4>
            <ul className="mt-3 space-y-2 text-sm text-muted-foreground">
              <li><Link to="/" className="hover:text-foreground">{t('landing.home')}</Link></li>
              <li><Link to="/services" className="hover:text-foreground">{t('nav.services')}</Link></li>
              <li><Link to="/contact" className="hover:text-foreground">{t('nav.contact')}</Link></li>
            </ul>
          </div>
          <div>
            <h4 className="font-display text-sm font-semibold text-foreground">{t('landing.legal')}</h4>
            <ul className="mt-3 space-y-2 text-sm text-muted-foreground">
              <li>
                <Link to="/mentions-legales" className="transition-colors hover:text-foreground hover:underline">
                  {t("landing.legalNotice")}
                </Link>
              </li>
              <li>
                <Link
                  to="/politique-confidentialite"
                  className="transition-colors hover:text-foreground hover:underline"
                >
                  {t("landing.privacyPolicy")}
                </Link>
              </li>
              <li>
                <Link to="/rgpd" className="transition-colors hover:text-foreground hover:underline">
                  {t("landing.gdpr")}
                </Link>
              </li>
              <li>
                <Link to="/conditions-generales" className="transition-colors hover:text-foreground hover:underline">
                  {t("landing.cgv")}
                </Link>
              </li>
              <li>
                <button
                  type="button"
                  onClick={reopenCookieConsent}
                  className="text-left transition-colors hover:text-foreground hover:underline"
                >
                  {t("landing.manageCookies")}
                </button>
              </li>
            </ul>
          </div>
          <div>
            <h4 className="font-display text-sm font-semibold text-foreground">{t('landing.contactTitle')}</h4>
            <ul className="mt-3 space-y-2 text-sm text-muted-foreground">
              <li className="flex items-center gap-2">
                <Phone className="h-4 w-4" /> {site?.contactPhone?.trim() || "—"}
              </li>
              <li className="flex items-center gap-2">
                <Mail className="h-4 w-4 shrink-0" />
                {site?.contactEmail?.trim() ? (
                  <a
                    href={`mailto:${site.contactEmail.trim()}`}
                    className="text-muted-foreground transition-colors hover:text-primary hover:underline"
                  >
                    {site.contactEmail.trim()}
                  </a>
                ) : (
                  <Link
                    to="/contact"
                    className="text-muted-foreground transition-colors hover:text-primary hover:underline"
                  >
                    {t("nav.contact")}
                  </Link>
                )}
              </li>
              <li className="flex items-start gap-2">
                <MapPin className="mt-0.5 h-4 w-4 shrink-0" />
                <span className="whitespace-pre-line">{site?.address?.trim() || t("landing.location")}</span>
              </li>
            </ul>
            {openingHours ? (
              <div className="mt-4">
                <h4 className="font-display text-sm font-semibold text-foreground">{t("landing.openingHours")}</h4>
                <p className="mt-2 whitespace-pre-line text-sm text-muted-foreground">{openingHours}</p>
              </div>
            ) : null}
          </div>
        </div>
        <div className="mt-8 border-t border-border pt-8 text-center text-sm text-muted-foreground">
          {t("landing.copyright", { companyName: legal.companyName })}
        </div>
      </div>
    </footer>
  );
}

export default Footer;
