import { Link } from "react-router-dom";
import { Droplets } from "lucide-react";
import { useTranslation } from "react-i18next";
import LanguageSwitcher from "@/components/LanguageSwitcher";
import { Button } from "@/components/ui/button";
import { CompanyBrandName } from "@/components/CompanyBrandName";
import { Footer } from "@/components/Footer";
import { PageSeo } from "@/components/seo/PageSeo";

export default function TermsConditions() {
  const { t } = useTranslation();

  return (
    <div className="flex min-h-screen flex-col bg-background">
      <PageSeo titleKey="seo.cgv.title" descriptionKey="seo.cgv.description" />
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
          <h1 className="text-foreground">{t("cgv.title")}</h1>
          <h2>{t("cgv.art1Title")}</h2>
          <p>{t("cgv.art1Body")}</p>
          <h2>{t("cgv.art2Title")}</h2>
          <p>{t("cgv.art2Body")}</p>
          <h2>{t("cgv.art3Title")}</h2>
          <p>{t("cgv.art3Body")}</p>
          <h2>{t("cgv.art4Title")}</h2>
          <p>{t("cgv.art4Body")}</p>
          <h2>{t("cgv.art5Title")}</h2>
          <p>{t("cgv.art5Body")}</p>
          <h2>{t("cgv.art6Title")}</h2>
          <p>{t("cgv.art6Body")}</p>
          <h2>{t("cgv.art7Title")}</h2>
          <p>{t("cgv.art7Body")}</p>
          <p>{t("cgv.art7Body2")}</p>
          <h2>{t("cgv.art8Title")}</h2>
          <p>{t("cgv.art8Body")}</p>
          <h2>{t("cgv.art9Title")}</h2>
          <p>{t("cgv.art9Body")}</p>
          <h2>{t("cgv.art10Title")}</h2>
          <p>{t("cgv.art10Body")}</p>
          <h2>{t("cgv.art11Title")}</h2>
          <p>{t("cgv.art11Body")}</p>
        </article>
        <Button variant="outline" asChild className="mt-10">
          <Link to="/">{t("legal.backHome")}</Link>
        </Button>
      </main>

      <Footer />
    </div>
  );
}
