import { Link } from "react-router-dom";
import {
  ArrowRight,
  BadgeCheck,
  CalendarClock,
  Eye,
  Languages,
  MapPin,
  ShieldCheck,
  Truck,
  Zap,
} from "lucide-react";
import type { LucideIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Button } from "@/components/ui/button";
import { PageSeo } from "@/components/seo/PageSeo";
import { PublicNavbar } from "@/components/PublicNavbar";
import { Footer } from "@/components/Footer";
import { usePublicGlobalSettings } from "@/hooks/usePublicGlobalSettings";

/** Format a euro threshold without trailing ".00" for whole amounts (50 → "50", 49.5 → "49.50"). */
function formatThreshold(value: number): string {
  return Number.isInteger(value) ? String(value) : value.toFixed(2);
}

const COMMITMENTS: { icon: LucideIcon; titleKey: string; bodyKey: string }[] = [
  { icon: BadgeCheck, titleKey: "about.commitment1Title", bodyKey: "about.commitment1Body" },
  { icon: Eye, titleKey: "about.commitment2Title", bodyKey: "about.commitment2Body" },
  { icon: MapPin, titleKey: "about.commitment3Title", bodyKey: "about.commitment3Body" },
  { icon: CalendarClock, titleKey: "about.commitment4Title", bodyKey: "about.commitment4Body" },
];

const AboutPage = () => {
  const { t } = useTranslation();
  const { data: site } = usePublicGlobalSettings();
  const threshold = site?.freeDeliveryThreshold ?? null;

  // Facts strip: the free-delivery item only appears when the threshold is configured (never blank).
  const facts: { icon: LucideIcon; label: string }[] = [
    { icon: Languages, label: t("about.factLanguages") },
    { icon: Zap, label: t("about.factExpress") },
    { icon: ShieldCheck, label: t("about.factSecure") },
    ...(threshold != null
      ? [{ icon: Truck, label: t("about.factFreeDelivery", { threshold: formatThreshold(threshold) }) }]
      : []),
  ];

  return (
    <div className="flex min-h-screen flex-col bg-background">
      <PageSeo titleKey="seo.about.title" descriptionKey="seo.about.description" />
      <PublicNavbar />

      <main className="flex-1">
        {/* Hero */}
        <section className="relative overflow-hidden py-20 lg:py-28">
          <div className="absolute inset-0 gradient-surface" />
          <div className="container relative mx-auto px-4 text-center">
            <h1 className="font-display text-4xl font-extrabold leading-tight text-foreground sm:text-5xl">
              {t("about.heroTitle")}
            </h1>
            <p className="mx-auto mt-6 max-w-2xl text-lg text-muted-foreground">{t("about.heroSubtitle")}</p>
          </div>
        </section>

        {/* Notre histoire / Notre mission */}
        <section className="py-20">
          <div className="container mx-auto max-w-3xl px-4">
            <h2 className="font-display text-3xl font-bold text-foreground">{t("about.historyTitle")}</h2>
            <p className="mt-4 text-muted-foreground">{t("about.historyBody")}</p>

            <h2 className="mt-14 font-display text-3xl font-bold text-foreground">{t("about.missionTitle")}</h2>
            <p className="mt-4 text-muted-foreground">{t("about.missionBody")}</p>
          </div>
        </section>

        {/* Nos engagements */}
        <section className="gradient-surface py-20">
          <div className="container mx-auto px-4">
            <div className="mb-12 text-center">
              <h2 className="font-display text-3xl font-bold text-foreground">{t("about.commitmentsTitle")}</h2>
              <p className="mt-3 text-muted-foreground">{t("about.commitmentsSubtitle")}</p>
            </div>
            <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-4">
              {COMMITMENTS.map(({ icon: Icon, titleKey, bodyKey }) => (
                <div
                  key={titleKey}
                  className="rounded-xl border border-border bg-card p-6 shadow-card transition-all duration-200 hover:-translate-y-1 hover:shadow-md"
                >
                  <div className="mb-4 flex h-12 w-12 items-center justify-center rounded-lg bg-primary/10">
                    <Icon className="h-6 w-6 text-primary" aria-hidden />
                  </div>
                  <h3 className="font-display text-lg font-semibold text-foreground">{t(titleKey)}</h3>
                  <p className="mt-2 text-sm text-muted-foreground">{t(bodyKey)}</p>
                </div>
              ))}
            </div>
          </div>
        </section>

        {/* Facts strip */}
        <section className="py-16">
          <div className="container mx-auto px-4">
            <h2 className="sr-only">{t("about.factsTitle")}</h2>
            <div className="grid grid-cols-2 gap-6 md:grid-cols-4">
              {facts.map((fact) => {
                const Icon = fact.icon;
                return (
                  <div
                    key={fact.label}
                    className="flex flex-col items-center gap-3 rounded-xl border border-border bg-card p-6 text-center shadow-card"
                  >
                    <div className="flex h-12 w-12 items-center justify-center rounded-full bg-primary/10">
                      <Icon className="h-6 w-6 text-primary" aria-hidden />
                    </div>
                    <span className="text-sm font-semibold text-foreground">{fact.label}</span>
                  </div>
                );
              })}
            </div>
          </div>
        </section>

        {/* Final CTA */}
        <section className="gradient-surface py-20">
          <div className="container mx-auto px-4 text-center">
            <h2 className="font-display text-3xl font-bold text-foreground">{t("about.ctaTitle")}</h2>
            <p className="mx-auto mt-3 max-w-xl text-muted-foreground">{t("about.ctaSubtitle")}</p>
            <div className="mt-8 flex flex-col items-center justify-center gap-3 sm:flex-row">
              <Link to="/services">
                <Button size="lg" variant="outline">
                  {t("about.ctaServices")}
                </Button>
              </Link>
              <Link to="/register">
                <Button size="lg" className="gap-2 gradient-hero border-0 text-primary-foreground shadow-lg hover:opacity-90">
                  {t("about.ctaRegister")} <ArrowRight className="h-4 w-4" />
                </Button>
              </Link>
            </div>
          </div>
        </section>
      </main>

      <Footer />
    </div>
  );
};

export default AboutPage;
