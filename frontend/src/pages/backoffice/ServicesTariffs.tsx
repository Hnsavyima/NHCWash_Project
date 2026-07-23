import { useCallback, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Pencil, Plus } from "lucide-react";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import { ServiceModal } from "@/components/backoffice/ServiceModal";
import { Button } from "@/components/ui/button";
import { Switch } from "@/components/ui/switch";
import { Badge } from "@/components/ui/badge";
import { ApiError } from "@/lib/api";
import {
  getAdminServiceCategories,
  getAdminServices,
  patchAdminServiceActive,
} from "@/services/adminServices";
import { serviceUnitPrice, type PricingUnit, type ServiceDto } from "@/types";
import { serviceUnit } from "@/lib/pricingUnit";
import type { TFunction } from "i18next";
import { toast } from "@/components/ui/sonner";
import { Pagination } from "@/components/ui/pagination";

function isActive(s: ServiceDto): boolean {
  return s.active !== false;
}

function unitLabel(t: TFunction, unit: PricingUnit): string {
  if (unit === "PER_KG") return String(t("backoffice.servicesTariffs.unitPerKg"));
  if (unit === "FLAT") return String(t("backoffice.servicesTariffs.unitFlat"));
  return String(t("backoffice.servicesTariffs.unitPerItem"));
}

export default function ServicesTariffs() {
  const { t, i18n } = useTranslation();
  const queryClient = useQueryClient();
  const lang = (i18n.language ?? "fr").split("-")[0] || "fr";

  const [modalOpen, setModalOpen] = useState(false);
  const [editingService, setEditingService] = useState<ServiceDto | null>(null);
  const [currentPage, setCurrentPage] = useState(1);

  const {
    data: services = [],
    isPending: loading,
    isError,
    error: queryError,
  } = useQuery({
    queryKey: ["adminServices", lang],
    queryFn: () => getAdminServices(lang),
  });

  const { data: categories = [] } = useQuery({
    queryKey: ["adminServiceCategories", lang],
    queryFn: () => getAdminServiceCategories(lang),
  });

  const error =
    isError && queryError instanceof ApiError
      ? queryError.message
      : isError
        ? t("backoffice.servicesTariffs.loadError")
        : null;

  const toggleMutation = useMutation({
    mutationFn: ({ id, checked }: { id: number; checked: boolean }) => patchAdminServiceActive(id, checked, lang),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["adminServices"] });
    },
    onError: (e: unknown) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.servicesTariffs.toggleError"));
    },
  });

  const openCreate = useCallback(() => {
    setEditingService(null);
    setModalOpen(true);
  }, []);

  const openEdit = useCallback((s: ServiceDto) => {
    setEditingService(s);
    setModalOpen(true);
  }, []);

  const toggleEnabled = (id: number, checked: boolean) => {
    toggleMutation.mutate({ id, checked });
  };

  const filteredData = services;

  useEffect(() => {
    setCurrentPage(1);
  }, [lang, services.length]);

  const ITEMS_PER_PAGE = 10;
  const totalPages = Math.ceil(filteredData.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(currentPage, totalPages || 1));
  const paginatedData = filteredData.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  return (
    <BackOfficeLayout>
      <div className="space-y-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h1 className="font-display text-2xl font-bold text-foreground">
              {t("backoffice.servicesTariffs.pageTitle")}
            </h1>
            <p className="text-sm text-muted-foreground">{t("backoffice.servicesTariffs.pageSubtitle")}</p>
          </div>
          <Button
            type="button"
            className="gradient-hero border-0 text-primary-foreground hover:opacity-90"
            onClick={openCreate}
          >
            <Plus className="mr-2 h-4 w-4" />
            {t("backoffice.servicesTariffs.addService")}
          </Button>
        </div>

        <ServiceModal
          open={modalOpen}
          onOpenChange={setModalOpen}
          service={editingService}
          categories={categories}
          lang={lang}
        />

        <DataFetchState loading={loading} error={error} empty={!loading && !error && services.length === 0}>
          <div className="overflow-hidden rounded-xl border border-border bg-card shadow-card">
            <div className="overflow-x-auto">
              <table className="w-full min-w-[720px] text-left text-sm">
                <thead>
                  <tr className="border-b border-border bg-muted/40 text-xs font-medium uppercase tracking-wider text-muted-foreground">
                    <th className="px-6 py-3">{t("backoffice.servicesTariffs.colService")}</th>
                    <th className="px-6 py-3">{t("backoffice.servicesTariffs.colDescription")}</th>
                    <th className="px-6 py-3">{t("backoffice.servicesTariffs.colPrice")}</th>
                    <th className="px-6 py-3">{t("backoffice.servicesTariffs.colUnit")}</th>
                    <th className="px-6 py-3">{t("backoffice.servicesTariffs.colStatus")}</th>
                    <th className="px-6 py-3 text-right">{t("backoffice.servicesTariffs.colActive")}</th>
                    <th className="px-6 py-3 text-right">{t("backoffice.servicesTariffs.colActions")}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {paginatedData.map((s) => {
                    const active = isActive(s);
                    const busy = toggleMutation.isPending && toggleMutation.variables?.id === s.id;
                    const price = serviceUnitPrice(s);
                    return (
                      <tr key={s.id} className="transition-colors hover:bg-muted/30">
                        <td className="px-6 py-4 font-medium text-foreground">{s.name}</td>
                        <td className="max-w-xs px-6 py-4 text-muted-foreground">
                          {s.description != null && s.description !== "" ? s.description : "—"}
                        </td>
                        <td className="whitespace-nowrap px-6 py-4 font-semibold tabular-nums text-foreground">
                          {price.toFixed(2)} €
                        </td>
                        <td className="whitespace-nowrap px-6 py-4 text-muted-foreground">
                          {unitLabel(t, serviceUnit(s))}
                        </td>
                        <td className="px-6 py-4">
                          {active ? (
                            <Badge className="bg-success/15 text-success hover:bg-success/20">
                              {t("backoffice.servicesTariffs.published")}
                            </Badge>
                          ) : (
                            <Badge variant="secondary">{t("backoffice.servicesTariffs.hidden")}</Badge>
                          )}
                        </td>
                        <td className="px-6 py-4 text-right">
                          <Switch
                            checked={active}
                            disabled={busy}
                            onCheckedChange={(c) => void toggleEnabled(s.id, c)}
                            aria-label={t("backoffice.servicesTariffs.colActive")}
                          />
                        </td>
                        <td className="px-6 py-4 text-right">
                          <Button
                            type="button"
                            variant="ghost"
                            size="icon"
                            className="h-9 w-9"
                            onClick={() => openEdit(s)}
                            aria-label={t("backoffice.servicesTariffs.editService")}
                          >
                            <Pencil className="h-4 w-4" />
                          </Button>
                        </td>
                      </tr>
                    );
                  })}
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
