import { Loader2 } from "lucide-react";
import { useTranslation } from "react-i18next";

type Props = {
  loading: boolean;
  error: string | null;
  empty?: boolean;
  emptyMessage?: string;
  children: React.ReactNode;
};

export function DataFetchState({ loading, error, empty, emptyMessage, children }: Props) {
  const { t } = useTranslation();
  if (loading) {
    return (
      <div className="flex flex-col items-center justify-center gap-3 py-20 text-muted-foreground">
        <Loader2 className="h-9 w-9 animate-spin text-primary" aria-hidden />
        <p className="text-sm">{t("services.loading")}</p>
      </div>
    );
  }
  if (error) {
    return (
      <div className="rounded-xl border border-destructive/30 bg-destructive/10 px-4 py-3 text-sm text-destructive" role="alert">
        {error}
      </div>
    );
  }
  if (empty) {
    return (
      <p className="py-14 text-center text-sm text-muted-foreground">{emptyMessage ?? t("backoffice.reportsPage.noData")}</p>
    );
  }
  return <>{children}</>;
}
