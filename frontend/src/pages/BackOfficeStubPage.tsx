import { useTranslation } from "react-i18next";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";

type Props = { titleKey: string };

export default function BackOfficeStubPage({ titleKey }: Props) {
  const { t } = useTranslation();
  return (
    <BackOfficeLayout>
      <div className="rounded-xl border border-border bg-card p-8 shadow-card">
        <h1 className="font-display text-xl font-semibold text-foreground">{t(titleKey)}</h1>
        <p className="mt-2 text-sm text-muted-foreground">{t("placeholder.sub")}</p>
      </div>
    </BackOfficeLayout>
  );
}
