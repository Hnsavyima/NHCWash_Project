import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { Button } from "@/components/ui/button";
import { PublicNavbar } from "@/components/PublicNavbar";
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
      <PublicNavbar />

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
