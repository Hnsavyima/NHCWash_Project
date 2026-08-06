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
          <h2>{t("legal.privacy.controllerTitle")}</h2>
          <p>{t("legal.privacy.controllerBody", v)}</p>
          <h2>{t("legal.privacy.hostingTitle")}</h2>
          <p>{t("legal.privacy.hostingBody")}</p>
          <h2>{t("legal.privacy.recipientsTitle")}</h2>
          <p>{t("legal.privacy.recipientsIntro")}</p>
          <table>
            <thead>
              <tr>
                <th>{t("legal.privacy.recipientsColName")}</th>
                <th>{t("legal.privacy.recipientsColRole")}</th>
                <th>{t("legal.privacy.recipientsColData")}</th>
                <th>{t("legal.privacy.recipientsColEntity")}</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td>{t("legal.privacy.recAwsName")}</td>
                <td>{t("legal.privacy.recAwsRole")}</td>
                <td>{t("legal.privacy.recAwsData")}</td>
                <td>{t("legal.privacy.recAwsEntity")}</td>
              </tr>
              <tr>
                <td>{t("legal.privacy.recStripeName")}</td>
                <td>{t("legal.privacy.recStripeRole")}</td>
                <td>{t("legal.privacy.recStripeData")}</td>
                <td>{t("legal.privacy.recStripeEntity")}</td>
              </tr>
              <tr>
                <td>{t("legal.privacy.recGoogleName")}</td>
                <td>{t("legal.privacy.recGoogleRole")}</td>
                <td>{t("legal.privacy.recGoogleData")}</td>
                <td>{t("legal.privacy.recGoogleEntity")}</td>
              </tr>
              <tr>
                <td>{t("legal.privacy.recQrName")}</td>
                <td>{t("legal.privacy.recQrRole")}</td>
                <td>{t("legal.privacy.recQrData")}</td>
                <td>{t("legal.privacy.recQrEntity")}</td>
              </tr>
              <tr>
                <td>{t("legal.privacy.recDeeplName")}</td>
                <td>{t("legal.privacy.recDeeplRole")}</td>
                <td>{t("legal.privacy.recDeeplData")}</td>
                <td>{t("legal.privacy.recDeeplEntity")}</td>
              </tr>
            </tbody>
          </table>
          <p>{t("legal.privacy.recipientsSccNote")}</p>
          <h3>{t("legal.privacy.qrTitle")}</h3>
          <p>{t("legal.privacy.qrBody")}</p>
          <h3>{t("legal.privacy.deeplTitle")}</h3>
          <p>{t("legal.privacy.deeplBody")}</p>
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
                <td>{t("legal.privacy.cookiesEmailItem")}</td>
                <td>{t("legal.privacy.cookiesEmailPurpose")}</td>
                <td>{t("legal.privacy.cookiesEmailDuration")}</td>
              </tr>
              <tr>
                <td>{t("legal.privacy.cookiesRolesItem")}</td>
                <td>{t("legal.privacy.cookiesRolesPurpose")}</td>
                <td>{t("legal.privacy.cookiesRolesDuration")}</td>
              </tr>
              <tr>
                <td>{t("legal.privacy.cookiesLangItem")}</td>
                <td>{t("legal.privacy.cookiesLangPurpose")}</td>
                <td>{t("legal.privacy.cookiesLangDuration")}</td>
              </tr>
              <tr>
                <td>{t("legal.privacy.cookiesLangStateItem")}</td>
                <td>{t("legal.privacy.cookiesLangStatePurpose")}</td>
                <td>{t("legal.privacy.cookiesLangStateDuration")}</td>
              </tr>
              <tr>
                <td>{t("legal.privacy.cookiesConsentItem")}</td>
                <td>{t("legal.privacy.cookiesConsentPurpose")}</td>
                <td>{t("legal.privacy.cookiesConsentDuration")}</td>
              </tr>
            </tbody>
          </table>
          <p>{t("legal.privacy.cookiesNote")}</p>
          <p>{t("legal.privacy.storageNoExpiry")}</p>
        </article>
        <Button variant="outline" asChild className="mt-10">
          <Link to="/">{t("legal.backHome")}</Link>
        </Button>
      </main>

      <Footer />
    </div>
  );
}
