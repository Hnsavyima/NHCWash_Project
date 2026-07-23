import { Link } from "react-router-dom";
import { Droplets } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useTranslation } from "react-i18next";
import LanguageSwitcher from "@/components/LanguageSwitcher";
import { CompanyBrandName } from "@/components/CompanyBrandName";

type Props = { titleKey: string; subKey?: string };

/** Minimal placeholder for routes linked from marketing header (e.g. contact, forgot password). */
export default function PlaceholderPage({ titleKey, subKey = "placeholder.sub" }: Props) {
  const { t } = useTranslation();
  return (
    <div className="flex min-h-screen flex-col bg-background">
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
      <main className="container mx-auto flex flex-1 flex-col items-center justify-center px-4 py-16 text-center">
        <h1 className="font-display text-2xl font-bold text-foreground">{t(titleKey)}</h1>
        <p className="mt-2 max-w-md text-muted-foreground">{t(subKey)}</p>
        <Button asChild className="mt-8">
          <Link to="/">{t("placeholder.backHome")}</Link>
        </Button>
      </main>
    </div>
  );
}
