import { useEffect, useMemo, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Search, X } from "lucide-react";
import { useTranslation } from "react-i18next";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import { Input } from "@/components/ui/input";
import { Pagination } from "@/components/ui/pagination";
import { ApiError } from "@/lib/api";
import { matchesUserSearch } from "@/lib/userSearch";
import { getStaffCustomers } from "@/services/staffCustomers";

const ITEMS_PER_PAGE = 10;

/**
 * Annuaire client — LECTURE SEULE, ouvert au personnel (réception et livraison) et aux admins.
 *
 * <p>Écran délibérément distinct de l'administration des comptes : celui-ci ne porte AUCUNE action
 * (pas d'activation, pas de réinitialisation de mot de passe, pas d'archivage, pas d'export). Il
 * répond au seul besoin de joindre un client quand une commande pose problème. Le périmètre
 * « comptes CLIENT uniquement » est appliqué côté serveur, pas ici.
 *
 * <p>Cet écran suit la convention i18n majoritaire du back-office (Commandes, Paiements, Planning),
 * et non le français en dur de l'administration des comptes.
 */
export default function CustomerDirectory() {
  const { t } = useTranslation();
  const [search, setSearch] = useState("");
  const [currentPage, setCurrentPage] = useState(1);

  const {
    data: customers = [],
    isPending: loading,
    isError,
    error: queryError,
  } = useQuery({
    queryKey: ["staff", "customers"],
    queryFn: getStaffCustomers,
  });

  const error = isError
    ? queryError instanceof ApiError || queryError instanceof Error
      ? queryError.message
      : t("backoffice.customerDirectory.loadError", { defaultValue: "Chargement impossible." })
    : null;

  // Le filtre porte sur la liste COMPLÈTE renvoyée par l'API, puis la pagination est recalculée :
  // la recherche couvre donc tous les clients, jamais la seule page affichée.
  const filtered = useMemo(
    () =>
      customers.filter((c) =>
        matchesUserSearch([c.id, c.firstName, c.lastName, c.email, c.phone, c.defaultAddressSummary], search),
      ),
    [customers, search],
  );

  useEffect(() => {
    setCurrentPage(1);
  }, [search, customers.length]);

  const totalPages = Math.ceil(filtered.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(currentPage, totalPages || 1));
  const paginated = filtered.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  const fullName = (c: { firstName: string | null; lastName: string | null }) =>
    [c.firstName, c.lastName].filter(Boolean).join(" ").trim() || "—";

  return (
    <BackOfficeLayout>
      <div className="space-y-6">
        <div>
          <h1 className="font-display text-2xl font-bold text-foreground">
            {t("backoffice.customerDirectory.title", { defaultValue: "Annuaire client" })}
          </h1>
          <p className="text-sm text-muted-foreground">
            {t("backoffice.customerDirectory.subtitle", {
              defaultValue: "Coordonnées des clients, en lecture seule.",
            })}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <div className="relative w-full max-w-sm">
            <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              className="pl-10 pr-10"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder={t("backoffice.customerDirectory.searchPlaceholder", {
                defaultValue: "Rechercher (n° de compte, nom, email, adresse)",
              })}
              aria-label={t("backoffice.customerDirectory.searchPlaceholder", {
                defaultValue: "Rechercher (n° de compte, nom, email, adresse)",
              })}
            />
            {search ? (
              <button
                type="button"
                onClick={() => setSearch("")}
                aria-label={t("backoffice.customerDirectory.clearSearch", { defaultValue: "Effacer la recherche" })}
                className="absolute right-2 top-1/2 -translate-y-1/2 rounded-full p-1 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            ) : null}
          </div>
          {search ? (
            <span className="text-sm text-muted-foreground">
              {t("backoffice.customerDirectory.resultCount", {
                count: filtered.length,
                defaultValue: "{{count}} résultat(s)",
              })}
            </span>
          ) : null}
        </div>

        <DataFetchState loading={loading} error={error} empty={!loading && !error && filtered.length === 0}>
          <div className="overflow-hidden rounded-xl border border-border bg-card shadow-card">
            <div className="overflow-x-auto">
              <table className="w-full min-w-[720px] text-left text-sm">
                <thead>
                  <tr className="border-b border-border bg-muted/40 text-xs font-medium uppercase tracking-wider text-muted-foreground">
                    <th className="px-6 py-3">{t("backoffice.customerDirectory.colName", { defaultValue: "Nom" })}</th>
                    <th className="px-6 py-3">{t("backoffice.customerDirectory.colEmail", { defaultValue: "Email" })}</th>
                    <th className="px-6 py-3">{t("backoffice.customerDirectory.colPhone", { defaultValue: "Téléphone" })}</th>
                    <th className="px-6 py-3">{t("backoffice.customerDirectory.colAddress", { defaultValue: "Adresse" })}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {paginated.map((c) => (
                    <tr key={c.id} className="transition-colors hover:bg-muted/30">
                      <td className="px-6 py-4 font-medium text-foreground">{fullName(c)}</td>
                      <td className="px-6 py-4 text-muted-foreground">
                        {c.email ? (
                          <a href={`mailto:${c.email}`} className="transition-colors hover:text-primary hover:underline">
                            {c.email}
                          </a>
                        ) : (
                          "—"
                        )}
                      </td>
                      <td className="whitespace-nowrap px-6 py-4 text-muted-foreground">
                        {c.phone ? (
                          <a href={`tel:${c.phone}`} className="transition-colors hover:text-primary hover:underline">
                            {c.phone}
                          </a>
                        ) : (
                          "—"
                        )}
                      </td>
                      <td
                        className="max-w-[260px] truncate px-6 py-4 text-muted-foreground"
                        title={c.defaultAddressSummary ?? undefined}
                      >
                        {c.defaultAddressSummary ?? "—"}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {totalPages > 1 ? (
              <div className="mt-4 border-t border-gray-100 pt-4 pb-2 dark:border-gray-800">
                <Pagination
                  className="border-t-0 bg-transparent"
                  currentPage={page}
                  totalPages={totalPages}
                  onPageChange={setCurrentPage}
                />
              </div>
            ) : null}
          </div>
        </DataFetchState>
      </div>
    </BackOfficeLayout>
  );
}
