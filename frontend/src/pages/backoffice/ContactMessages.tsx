import { useEffect, useMemo, useState } from "react";
import { Eye, Mail } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Pagination } from "@/components/ui/pagination";
import { ApiError } from "@/lib/api";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";
import { getAdminContacts, markAdminContactRead } from "@/services/adminContacts";
import type { ContactMessageDto } from "@/types";
import { toast } from "@/components/ui/sonner";

const ITEMS_PER_PAGE = 10;

function formatDate(iso: string | null, locale: string): string {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return "—";
  return d.toLocaleString(locale, {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function excerpt(text: string, max = 80): string {
  const t = text.replace(/\s+/g, " ").trim();
  return t.length > max ? `${t.slice(0, max)}…` : t;
}

export default function ContactMessages() {
  const { t, i18n } = useTranslation();
  const queryClient = useQueryClient();
  const [currentPage, setCurrentPage] = useState(1);
  const [selected, setSelected] = useState<ContactMessageDto | null>(null);
  const locale = dateLocaleFromI18n(i18n.language);

  const {
    data: messages = [],
    isPending: loading,
    isError,
    error: queryError,
  } = useQuery({
    queryKey: ["admin-contacts"],
    queryFn: getAdminContacts,
  });

  const error =
    isError && queryError
      ? queryError instanceof ApiError
        ? queryError.message
        : t("backoffice.contacts.loadError")
      : null;

  const totalPages = Math.ceil(messages.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(currentPage, totalPages || 1));
  const paginated = messages.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  useEffect(() => {
    setCurrentPage(1);
  }, [messages.length]);

  const openMessage = async (msg: ContactMessageDto) => {
    setSelected(msg);
    if (msg.read) return;
    try {
      await markAdminContactRead(msg.id);
      queryClient.invalidateQueries({ queryKey: ["admin-contacts"] });
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.contacts.markReadError"));
    }
  };

  const contactLine = (m: ContactMessageDto) =>
    [m.email, m.phone].filter((v) => v && v.trim()).join(" · ") || "—";

  return (
    <BackOfficeLayout>
      <div className="space-y-6">
        <div>
          <h1 className="font-display text-2xl font-bold text-foreground">{t("backoffice.contacts.title")}</h1>
          <p className="text-sm text-muted-foreground">{t("backoffice.contacts.subtitle")}</p>
        </div>

        <DataFetchState loading={loading} error={error} empty={false}>
          <>
            {!loading && !error && messages.length === 0 ? (
              <div className="flex flex-col items-center justify-center rounded-xl border border-border bg-card p-12 text-center shadow-card">
                <Mail className="h-12 w-12 text-muted-foreground/50" />
                <h3 className="mt-4 font-display text-lg font-semibold text-foreground">{t("backoffice.contacts.emptyTitle")}</h3>
                <p className="mt-1 text-sm text-muted-foreground">{t("backoffice.contacts.emptySub")}</p>
              </div>
            ) : null}

            {!loading && !error && messages.length > 0 ? (
              <div className="overflow-hidden rounded-xl border border-border bg-card shadow-card">
                <div className="overflow-x-auto">
                  <table className="w-full min-w-[900px] text-left text-sm">
                    <thead>
                      <tr className="border-b border-border bg-muted/40 text-xs font-medium uppercase tracking-wider text-muted-foreground">
                        <th className="px-6 py-3">{t("backoffice.contacts.colState")}</th>
                        <th className="px-6 py-3">{t("backoffice.contacts.colName")}</th>
                        <th className="px-6 py-3">{t("backoffice.contacts.colContact")}</th>
                        <th className="px-6 py-3">{t("backoffice.contacts.colSubject")}</th>
                        <th className="px-6 py-3">{t("backoffice.contacts.colMessage")}</th>
                        <th className="px-6 py-3">{t("backoffice.contacts.colDate")}</th>
                        <th className="px-6 py-3 text-right">{t("backoffice.actions")}</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-border">
                      {paginated.map((m) => (
                        <tr
                          key={m.id}
                          className={`transition-colors hover:bg-muted/30 ${m.read ? "" : "bg-primary/5"}`}
                        >
                          <td className="px-6 py-4">
                            {m.read ? (
                              <span className="text-xs text-muted-foreground">{t("backoffice.contacts.stateRead")}</span>
                            ) : (
                              <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-primary">
                                <span className="h-2 w-2 rounded-full bg-primary" aria-hidden />
                                {t("backoffice.contacts.stateUnread")}
                              </span>
                            )}
                          </td>
                          <td className={`px-6 py-4 text-foreground ${m.read ? "" : "font-semibold"}`}>{m.name}</td>
                          <td className="px-6 py-4 text-muted-foreground">{contactLine(m)}</td>
                          <td className={`px-6 py-4 text-foreground ${m.read ? "" : "font-semibold"}`}>{m.subject}</td>
                          <td className="px-6 py-4 text-muted-foreground">{excerpt(m.message)}</td>
                          <td className="whitespace-nowrap px-6 py-4 text-muted-foreground">{formatDate(m.createdAt, locale)}</td>
                          <td className="px-6 py-4 text-right">
                            <Button variant="outline" size="sm" className="gap-1.5" onClick={() => void openMessage(m)}>
                              <Eye className="h-4 w-4" />
                              {t("backoffice.view")}
                            </Button>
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
            ) : null}
          </>
        </DataFetchState>

        <Dialog open={selected != null} onOpenChange={(open) => !open && setSelected(null)}>
          <DialogContent className="sm:max-w-lg">
            <DialogHeader>
              <DialogTitle>{selected?.subject}</DialogTitle>
              <DialogDescription>
                {selected ? `${selected.name} — ${contactLine(selected)}` : null}
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-3">
              <p className="text-xs text-muted-foreground">{selected ? formatDate(selected.createdAt, locale) : null}</p>
              <div className="max-h-[50vh] overflow-y-auto whitespace-pre-wrap rounded-lg border border-border bg-muted/30 p-4 text-sm text-foreground">
                {selected?.message}
              </div>
              {selected?.email ? (
                <Button asChild variant="outline" size="sm" className="gap-1.5">
                  <a href={`mailto:${selected.email}?subject=${encodeURIComponent(`Re: ${selected.subject}`)}`}>
                    <Mail className="h-4 w-4" />
                    {t("backoffice.contacts.replyByEmail")}
                  </a>
                </Button>
              ) : null}
            </div>
          </DialogContent>
        </Dialog>
      </div>
    </BackOfficeLayout>
  );
}
