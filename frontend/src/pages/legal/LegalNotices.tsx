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

export default function LegalNotices() {
  const { t } = useTranslation();
  const { data: site } = usePublicGlobalSettings();
  const v = siteLegalInterpolation(site);

  return (
    <div className="flex min-h-screen flex-col bg-background">
      <PageSeo titleKey="seo.legalNotices.title" descriptionKey="seo.legalNotices.description" />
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
          <h1 className="text-foreground">{t("legal.notices.title")}</h1>
          <p>{t("legal.notices.intro")}</p>
          <h2>{t("legal.notices.publisherTitle")}</h2>
          <p>{t("legal.notices.publisherBody", v)}</p>
          <h2>{t("legal.notices.contactTitle")}</h2>
          <p>{t("legal.notices.contactBody", v)}</p>
          <h2>{t("legal.notices.hostingTitle")}</h2>
          <p>{t("legal.notices.hostingBody", v)}</p>
          <h2>{t("legal.notices.ipTitle")}</h2>
          <p>{t("legal.notices.ipBody")}</p>
        </article>
        <Button variant="outline" asChild className="mt-10">
          <Link to="/">{t("legal.backHome")}</Link>
        </Button>
      </main>

      <Footer />
    </div>
  );
}
