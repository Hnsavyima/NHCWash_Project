import { Link } from "react-router-dom";
import { Droplets } from "lucide-react";
import { useTranslation } from "react-i18next";
import LanguageSwitcher from "@/components/LanguageSwitcher";
import { Button } from "@/components/ui/button";
import { CompanyBrandName } from "@/components/CompanyBrandName";
import { usePublicGlobalSettings } from "@/hooks/usePublicGlobalSettings";
import { siteLegalInterpolation } from "@/lib/siteLegalInterpolation";
import { Footer } from "@/components/Footer";
import { PageSeo } from "@/components/seo/PageSeo";

export default function Gdpr() {
  const { t } = useTranslation();
  const { data: site } = usePublicGlobalSettings();
  const v = siteLegalInterpolation(site);

  return (
    <div className="flex min-h-screen flex-col bg-background">
      <PageSeo titleKey="seo.gdpr.title" descriptionKey="seo.gdpr.description" />
      <header className="border-b border-border px-4 py-4">
        <div className="container mx-auto flex items-center justify-between">
          <Link to="/" className="flex items-center gap-2">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg gradient-hero">
              <Droplets className="h-5 w-5 text-primary-foreground" />
            </div>
            <CompanyBrandName className="font-display text-xl font-bold text-foreground" />
          </Link>
          <LanguageSwitcher />
        </div>
      </header>

      <main className="container mx-auto max-w-3xl flex-1 px-4 py-10 md:py-14">
        <article className="prose prose-neutral max-w-none dark:prose-invert prose-headings:font-display prose-p:text-foreground/90 prose-li:text-foreground/90">
          <h1 className="text-foreground">{t("legal.gdpr.title")}</h1>
          <p>{t("legal.gdpr.intro")}</p>
          <h2>{t("legal.gdpr.accessTitle")}</h2>
          <p>{t("legal.gdpr.accessBody")}</p>
          <h2>{t("legal.gdpr.rectifyTitle")}</h2>
          <p>{t("legal.gdpr.rectifyBody")}</p>
          <h2>{t("legal.gdpr.deleteTitle")}</h2>
          <p>{t("legal.gdpr.deleteBody")}</p>
          <h2>{t("legal.gdpr.otherRightsTitle")}</h2>
          <p>{t("legal.gdpr.otherRightsBody")}</p>
          <h2>{t("legal.gdpr.retentionTitle")}</h2>
          <p>{t("legal.gdpr.retentionBody")}</p>
          <h2>{t("legal.gdpr.transfersTitle")}</h2>
          <p>{t("legal.gdpr.transfersBody")}</p>
          <h2>{t("legal.gdpr.supervisoryTitle")}</h2>
          <p>{t("legal.gdpr.supervisoryBody")}</p>
          <p>{t("legal.gdpr.outro", v)}</p>
        </article>
        <Button variant="outline" asChild className="mt-10">
          <Link to="/">{t("legal.backHome")}</Link>
        </Button>
      </main>

      <Footer />
    </div>
  );
}
