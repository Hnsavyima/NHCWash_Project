import { useEffect, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { Droplets, LayoutDashboard, Menu, ShoppingBag, PlusCircle, FileText, User, LogOut } from "lucide-react";
import { useTranslation } from "react-i18next";
import LanguageSwitcher from "@/components/LanguageSwitcher";
import { CompanyBrandName } from "@/components/CompanyBrandName";
import UserAccountMenu from "@/components/UserAccountMenu";
import { Footer } from "@/components/Footer";
import { Sheet, SheetContent, SheetTitle } from "@/components/ui/sheet";
import { useAuth } from "@/auth/AuthContext";

const ClientLayout = ({ children }: { children: React.ReactNode }) => {
  const { t } = useTranslation();
  const location = useLocation();
  const navigate = useNavigate();
  const { user, logout } = useAuth();
  // --- Tiroir de navigation mobile (< lg) — bloc additif, voir le <Sheet> en bas de ce fichier. ---
  const [navOpen, setNavOpen] = useState(false);
  // Toute navigation ferme le tiroir (même motif que PublicNavbar) : sans cela, il resterait ouvert
  // par-dessus la page d'arrivée.
  useEffect(() => {
    setNavOpen(false);
  }, [location.pathname]);

  const handleLogout = () => {
    logout();
    navigate("/");
  };

  const navItems = [
    { icon: LayoutDashboard, label: t("sidebar.dashboard"), to: "/dashboard" },
    { icon: PlusCircle, label: t("sidebar.newOrder"), to: "/dashboard/new-order" },
    { icon: ShoppingBag, label: t("sidebar.myOrders"), to: "/dashboard/orders" },
    { icon: FileText, label: t("sidebar.invoices"), to: "/dashboard/invoices" },
    { icon: User, label: t("sidebar.profile"), to: "/dashboard/profile" },
  ];

  // Colonne extérieure : la RANGÉE (barre latérale + contenu) puis le pied de page EN DESSOUS, sur
  // toute la largeur — même ossature que les pages publiques (cf. AboutPage). Placer le pied de page
  // dans <main> le faisait commencer au bord droit de la barre latérale, qui le coupait en deux.
  return (
    <div className="flex min-h-screen flex-col bg-background">
      {/* `flex-1` : la rangée occupe toute la hauteur restante, donc sur une page courte le pied
          de page reste collé en bas de la fenêtre au lieu de flotter au milieu. */}
      <div className="flex flex-1">
        <aside className="hidden w-64 min-w-[12rem] max-w-[20rem] shrink-0 border-r border-border bg-card lg:block xl:w-72">
          <div className="flex h-full flex-col">
            <div className="flex items-center gap-2 border-b border-border px-6 py-5">
              {/* La marque est le retour vers le site public : depuis l'espace client, aucun autre
                  chemin n'y ramenait sans se déconnecter. */}
              <Link
                to="/"
                className="flex min-w-0 items-center gap-2 transition-opacity hover:opacity-80"
                title={t("nav.publicSite", { defaultValue: "Voir le site public" })}
              >
                <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg gradient-hero">
                  <Droplets className="h-4 w-4 text-primary-foreground" />
                </div>
                <CompanyBrandName className="min-w-0 font-display text-lg font-bold text-foreground" />
              </Link>
            </div>
            <nav className="flex-1 space-y-1 px-3 py-4">
              {navItems.map((item) => {
                const active = location.pathname === item.to;
                return (
                  <Link
                    key={item.to}
                    to={item.to}
                    className={`flex min-w-0 items-start gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors ${
                      active ? "bg-primary/10 text-primary" : "text-muted-foreground hover:bg-muted hover:text-foreground"
                    }`}
                  >
                    <item.icon className="mt-0.5 h-4 w-4 shrink-0" />
                    <span className="min-w-0 flex-1 break-words leading-snug">{item.label}</span>
                  </Link>
                );
              })}
            </nav>
            <div className="border-t border-border px-3 py-4">
              <button
                type="button"
                onClick={handleLogout}
                className="flex w-full min-w-0 items-start gap-3 rounded-lg px-3 py-2.5 text-left text-sm font-medium text-muted-foreground hover:bg-muted hover:text-foreground"
              >
                <LogOut className="mt-0.5 h-4 w-4 shrink-0" />
                <span className="min-w-0 flex-1 break-words leading-snug">{t("nav.logout")}</span>
              </button>
            </div>
          </div>
        </aside>

        {/* `min-w-0` est OBLIGATOIRE, pas cosmétique : `flex-1` laisse `min-width: auto`, donc la largeur
            plancher de <main> est la largeur MIN-CONTENT de son contenu. Une seule ligne en
            `white-space: nowrap` (les résumés de services tronqués) suffit alors à élargir toute la
            colonne au-delà du viewport, et c'est la page entière — cartes de statistiques comprises —
            qui déborde horizontalement. Mesuré : 1769px au lieu de 1594px à 1882px de viewport. */}
        <main className="min-w-0 flex-1">
          <header className="flex flex-wrap items-center justify-between gap-3 border-b border-border bg-card px-6 py-4">
            {/* Bloc additif : hamburger + marque, groupés pour que `justify-between` garde deux pôles. */}
            <div className="flex min-w-0 items-center gap-2 lg:hidden">
              <button
                type="button"
                className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
                onClick={() => setNavOpen(true)}
                aria-label={t("nav.openMenu", { defaultValue: "Ouvrir le menu" })}
                aria-expanded={navOpen}
                title={t("nav.openMenu", { defaultValue: "Ouvrir le menu" })}
              >
                <Menu className="h-5 w-5" aria-hidden />
              </button>
              <Link
                to="/"
                className="flex min-w-0 items-center gap-2 transition-opacity hover:opacity-80"
                title={t("nav.publicSite", { defaultValue: "Voir le site public" })}
              >
                <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg gradient-hero">
                  <Droplets className="h-4 w-4 text-primary-foreground" />
                </div>
                <CompanyBrandName className="min-w-0 font-display font-bold text-foreground" />
              </Link>
            </div>
            <div className="hidden lg:block">
              <h2 className="font-display text-lg font-semibold text-foreground">
                {[...navItems]
                  .sort((a, b) => b.to.length - a.to.length)
                  .find((i) => location.pathname === i.to || location.pathname.startsWith(`${i.to}/`))?.label ||
                  t("sidebar.dashboard")}
              </h2>
            </div>
            <div className="flex min-w-0 flex-wrap items-center justify-end gap-2 sm:gap-4">
              <LanguageSwitcher />
              <UserAccountMenu variant="client" />
            </div>
          </header>
          <div className="p-6">{children}</div>
        </main>
      </div>

      {/* PHASE 5 — pied de page public sur TOUT l'espace client, tunnel de commande compris
          (décision propriétaire). Volontairement absent du back-office, qui est un outil interne.
          Le composant lit lui-même usePublicGlobalSettings : la clé react-query est partagée avec
          le site public, donc aucune requête supplémentaire ici. */}
      <Footer />

      {/* --- PHASE 4 : tiroir de navigation mobile (< lg). Bloc entièrement additif. ---
          Rendu par un portail Radix (position: fixed, hors du flux) : il ne contribue donc PAS à la
          largeur min-content de <main> et ne peut pas réintroduire le débordement horizontal.
          Radix fournit le piège à focus, le retour du focus au déclencheur, Échap, le clic sur
          l'arrière-plan et le verrouillage du défilement. */}
      <Sheet open={navOpen} onOpenChange={setNavOpen}>
        <SheetContent side="left" className="p-0" aria-describedby={undefined}>
          <SheetTitle className="sr-only">{t("nav.menu", { defaultValue: "Menu de navigation" })}</SheetTitle>
          <div className="flex h-full flex-col">
            <div className="flex items-center gap-2 border-b border-border px-6 py-5 pr-12">
              <Link
                to="/"
                className="flex min-w-0 items-center gap-2 transition-opacity hover:opacity-80"
                title={t("nav.publicSite", { defaultValue: "Voir le site public" })}
              >
                <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg gradient-hero">
                  <Droplets className="h-4 w-4 text-primary-foreground" />
                </div>
                <CompanyBrandName className="min-w-0 font-display text-lg font-bold text-foreground" />
              </Link>
            </div>
            <nav className="flex-1 space-y-1 overflow-y-auto px-3 py-4">
              {navItems.map((item) => {
                const active = location.pathname === item.to;
                return (
                  <Link
                    key={item.to}
                    to={item.to}
                    className={`flex min-w-0 items-start gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors ${
                      active ? "bg-primary/10 text-primary" : "text-muted-foreground hover:bg-muted hover:text-foreground"
                    }`}
                  >
                    <item.icon className="mt-0.5 h-4 w-4 shrink-0" />
                    <span className="min-w-0 flex-1 break-words leading-snug">{item.label}</span>
                  </Link>
                );
              })}
            </nav>
            <div className="border-t border-border px-3 py-4">
              <button
                type="button"
                onClick={handleLogout}
                className="flex w-full min-w-0 items-start gap-3 rounded-lg px-3 py-2.5 text-left text-sm font-medium text-muted-foreground hover:bg-muted hover:text-foreground"
              >
                <LogOut className="mt-0.5 h-4 w-4 shrink-0" />
                <span className="min-w-0 flex-1 break-words leading-snug">{t("nav.logout")}</span>
              </button>
            </div>
          </div>
        </SheetContent>
      </Sheet>
    </div>
  );
};

export default ClientLayout;
