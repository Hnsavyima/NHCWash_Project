import { Loader2 } from "lucide-react";

type Props = {
  loading: boolean;
  error: string | null;
  empty?: boolean;
  emptyMessage?: string;
  children: React.ReactNode;
};

export function DataFetchState({ loading, error, empty, emptyMessage, children }: Props) {
  if (loading) {
    return (
      <div className="flex flex-col items-center justify-center gap-3 py-20 text-muted-foreground">
        <Loader2 className="h-9 w-9 animate-spin text-primary" aria-hidden />
        <p className="text-sm">Chargement…</p>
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
      <p className="py-14 text-center text-sm text-muted-foreground">{emptyMessage ?? "Aucune donnée trouvée."}</p>
    );
  }
  return <>{children}</>;
}
