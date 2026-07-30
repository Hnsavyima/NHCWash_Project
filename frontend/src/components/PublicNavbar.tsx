import { useEffect, useState } from "react";
import { Link, useLocation } from "react-router-dom";
import { Droplets, Menu, X } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Button } from "@/components/ui/button";
import { NavLink } from "@/components/NavLink";
import LanguageSwitcher from "@/components/LanguageSwitcher";
import { CompanyBrandName } from "@/components/CompanyBrandName";
import { useAuth } from "@/auth/AuthContext";
import { getPostLoginPath } from "@/auth/postLoginRedirect";

/** Public navigation targets, shared by the desktop bar and the mobile menu. */
const NAV_ITEMS = [
  { to: "/", labelKey: "nav.home", end: true },
  { to: "/services", labelKey: "nav.services" },
  { to: "/about", labelKey: "nav.about" },
  { to: "/contact", labelKey: "nav.contact" },
] as const;

/**
 * Barre de navigation publique partagée par toutes les pages non authentifiées (accueil, services,
 * à propos, contact, pages légales, page avis). Extraite des en-têtes dupliqués in-line de chaque
 * page : une seule source pour la marque, les liens (avec état actif), le sélecteur de langue et les
 * boutons de connexion.
 *
 * L'état connecté est géré : un visiteur authentifié (ex. sur /review) voit « Mon espace » au lieu de
 * Connexion / Créer un compte. Les layouts authentifiés (dashboard client, back-office) ne sont pas
 * concernés.
 */
export function PublicNavbar() {
  const { t } = useTranslation();
  const { user } = useAuth();
  const location = useLocation();
  const [open, setOpen] = useState(false);

  // Close the mobile menu on any client-side navigation (route change).
  useEffect(() => {
    setOpen(false);
  }, [location.pathname]);

  const dashboardPath = user ? getPostLoginPath(user.roles) : null;

  const authButtons = (block: boolean) =>
    dashboardPath ? (
      <Link to={dashboardPath} className={block ? "block" : undefined}>
        <Button size="sm" className={block ? "w-full" : undefined}>
          {t("nav.mySpace")}
        </Button>
      </Link>
    ) : (
      <>
        <Link to="/login" className={block ? "block" : undefined}>
          <Button variant="ghost" size="sm" className={block ? "w-full justify-start" : undefined}>
            {t("nav.login")}
          </Button>
        </Link>
        <Link to="/register" className={block ? "block" : undefined}>
          <Button size="sm" className={block ? "w-full" : undefined}>
            {t("nav.register")}
          </Button>
        </Link>
      </>
    );

  return (
    <header className="sticky top-0 z-50 glass">
      <div className="container mx-auto flex items-center justify-between px-4 py-4">
        <Link to="/" className="flex items-center gap-2">
          <div className="flex h-9 w-9 items-center justify-center rounded-lg gradient-hero">
            <Droplets className="h-5 w-5 text-primary-foreground" />
          </div>
          <CompanyBrandName className="font-display text-xl font-bold text-foreground" />
        </Link>

        <nav className="hidden items-center gap-8 md:flex">
          {NAV_ITEMS.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className="text-sm font-medium text-muted-foreground transition-colors hover:text-foreground"
              activeClassName="text-foreground"
            >
              {t(item.labelKey)}
            </NavLink>
          ))}
        </nav>

        <div className="flex items-center gap-3">
          <LanguageSwitcher />
          <div className="hidden items-center gap-3 md:flex">{authButtons(false)}</div>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            className="md:hidden"
            aria-label={t("nav.accountMenu")}
            aria-expanded={open}
            onClick={() => setOpen((v) => !v)}
          >
            {open ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </Button>
        </div>
      </div>

      {open && (
        <div className="border-t border-border bg-background md:hidden">
          <nav className="container mx-auto flex flex-col gap-1 px-4 py-3">
            {NAV_ITEMS.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                onClick={() => setOpen(false)}
                className="rounded-md px-2 py-2 text-sm font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
                activeClassName="bg-muted text-foreground"
              >
                {t(item.labelKey)}
              </NavLink>
            ))}
            <div className="mt-2 flex flex-col gap-2 border-t border-border pt-3">{authButtons(true)}</div>
          </nav>
        </div>
      )}
    </header>
  );
}

export default PublicNavbar;
