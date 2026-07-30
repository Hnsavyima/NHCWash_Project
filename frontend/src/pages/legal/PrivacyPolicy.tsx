import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { Button } from "@/components/ui/button";
import { PublicNavbar } from "@/components/PublicNavbar";
import { usePublicGlobalSettings } from "@/hooks/usePublicGlobalSettings";
import { siteLegalInterpolation } from "@/lib/siteLegalInterpolation";
import { Footer } from "@/components/Footer";
import { PageSeo } from "@/components/seo/PageSeo";

export default function PrivacyPolicy() {
  const { t } = useTranslation();
  const { data: site } = usePublicGlobalSettings();
  const v = siteLegalInterpolation(site);

  return (
    <div className="flex min-h-screen flex-col bg-background">
      <PageSeo titleKey="seo.privacy.title" descriptionKey="seo.privacy.description" />
      <PublicNavbar />

      <main className="container mx-auto max-w-3xl flex-1 px-4 py-10 md:py-14">
        <article className="prose prose-neutral max-w-none dark:prose-invert prose-headings:font-display prose-p:text-foreground/90 prose-li:text-foreground/90">
          <h1 className="text-foreground">{t("legal.privacy.title")}</h1>
          <p>{t("legal.privacy.intro", v)}</p>
          <h2>{t("legal.privacy.addressesTitle")}</h2>
          <p>{t("legal.privacy.addressesBody")}</p>
          <h2>{t("legal.privacy.paymentsTitle")}</h2>
          <p>{t("legal.privacy.paymentsBody", v)}</p>
          <p>{t("legal.privacy.stripeGdpr", v)}</p>
          <h2>{t("legal.privacy.cookiesTitle")}</h2>
          <p>{t("legal.privacy.cookiesIntro")}</p>
          <table>
            <thead>
              <tr>
                <th>{t("legal.privacy.cookiesColItem")}</th>
                <th>{t("legal.privacy.cookiesColPurpose")}</th>
                <th>{t("legal.privacy.cookiesColDuration")}</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td>{t("legal.privacy.cookiesTokenItem")}</td>
                <td>{t("legal.privacy.cookiesTokenPurpose")}</td>
                <td>{t("legal.privacy.cookiesTokenDuration")}</td>
              </tr>
              <tr>
                <td>{t("legal.privacy.cookiesLangItem")}</td>
                <td>{t("legal.privacy.cookiesLangPurpose")}</td>
                <td>{t("legal.privacy.cookiesLangDuration")}</td>
              </tr>
              <tr>
                <td>{t("legal.privacy.cookiesConsentItem")}</td>
                <td>{t("legal.privacy.cookiesConsentPurpose")}</td>
                <td>{t("legal.privacy.cookiesConsentDuration")}</td>
              </tr>
            </tbody>
          </table>
          <p>{t("legal.privacy.cookiesNote")}</p>
        </article>
        <Button variant="outline" asChild className="mt-10">
          <Link to="/">{t("legal.backHome")}</Link>
        </Button>
      </main>

      <Footer />
    </div>
  );
}
