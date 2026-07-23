import type { LucideIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";

type BackOfficeWipShellProps = {
  titleKey: string;
  descriptionKey: string;
  icon: LucideIcon;
};

/**
 * Shared “work in progress” layout: matches AdminDashboard spacing (`space-y-6`) and card styling.
 */
export default function BackOfficeWipShell({ titleKey, descriptionKey, icon: Icon }: BackOfficeWipShellProps) {
  const { t } = useTranslation();

  return (
    <BackOfficeLayout>
      <div className="space-y-6">
        <div>
          <h1 className="font-display text-2xl font-bold text-foreground">{t(titleKey)}</h1>
        </div>

        <div className="rounded-xl border border-border bg-card p-10 shadow-card sm:p-14">
          <div className="mx-auto max-w-lg text-center">
            <div className="mx-auto mb-6 flex h-16 w-16 items-center justify-center rounded-full bg-primary/10">
              <Icon className="h-8 w-8 text-primary" aria-hidden />
            </div>
            <h2 className="font-display text-xl font-semibold text-foreground">{t("backoffice.wip.moduleTitle")}</h2>
            <p className="mt-3 text-sm leading-relaxed text-muted-foreground">{t(descriptionKey)}</p>
          </div>
        </div>
      </div>
    </BackOfficeLayout>
  );
}
