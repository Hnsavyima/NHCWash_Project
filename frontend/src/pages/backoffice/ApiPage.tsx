import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Copy, KeyRound, Loader2, Trash2, Upload } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Pagination } from "@/components/ui/pagination";
import { toast } from "@/components/ui/sonner";
import { copyToClipboard } from "@/lib/copyToClipboard";
import { ApiError } from "@/lib/api";
import {
  createAdminApiKey,
  deleteAdminApiKey,
  downloadAdminBackupJson,
  importAdminBackupJson,
  listAdminApiKeys,
} from "@/services/adminApiManagement";
import type { ApiKeyListItemDto, CreateApiKeyResponseDto } from "@/types";

const API_KEYS_QUERY_KEY = ["admin", "api-keys"] as const;

function formatDate(iso: string | null, locale: string): string {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString(locale.replace("_", "-"), {
    dateStyle: "medium",
    timeStyle: "short",
  });
}

export default function ApiPage() {
  const { t, i18n } = useTranslation();
  const queryClient = useQueryClient();
  const locale = i18n.language || "fr";

  const [generateOpen, setGenerateOpen] = useState(false);
  const [newKeyName, setNewKeyName] = useState("");
  const [revealOpen, setRevealOpen] = useState(false);
  const [revealed, setRevealed] = useState<CreateApiKeyResponseDto | null>(null);
  const [revokeTarget, setRevokeTarget] = useState<ApiKeyListItemDto | null>(null);
  const [currentPage, setCurrentPage] = useState(1);

  const { data: keys = [], isLoading, error } = useQuery({
    queryKey: API_KEYS_QUERY_KEY,
    queryFn: listAdminApiKeys,
  });

  const activeKeys = useMemo(() => keys.filter((k) => k.active), [keys]);

  const sourceData = activeKeys;

  useEffect(() => {
    setCurrentPage(1);
  }, [activeKeys.length]);

  const ITEMS_PER_PAGE = 10;
  const totalPages = Math.ceil(sourceData.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(currentPage, totalPages || 1));
  const paginatedData = sourceData.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  const createMutation = useMutation({
    mutationFn: (name: string) => createAdminApiKey(name),
    onSuccess: (res) => {
      setGenerateOpen(false);
      setNewKeyName("");
      setRevealed(res);
      setRevealOpen(true);
      void queryClient.invalidateQueries({ queryKey: API_KEYS_QUERY_KEY });
    },
    onError: (e) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.apiPage.createError"));
    },
  });

  const deleteMutation = useMutation({
    mutationFn: deleteAdminApiKey,
    onSuccess: () => {
      setRevokeTarget(null);
      void queryClient.invalidateQueries({ queryKey: API_KEYS_QUERY_KEY });
      toast.success(t("backoffice.apiPage.revokeSuccess"));
    },
    onError: (e) => {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.apiPage.deleteError"));
    },
  });

  const [backupLoading, setBackupLoading] = useState(false);

  const handleBackupDownload = useCallback(async () => {
    setBackupLoading(true);
    try {
      const blob = await downloadAdminBackupJson();
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `nhcwash-export-${new Date().toISOString().slice(0, 10)}.json`;
      a.style.display = "none";
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      window.URL.revokeObjectURL(url);
      toast.success(t("backoffice.apiPage.backupSuccess"));
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.apiPage.backupError"));
    } finally {
      setBackupLoading(false);
    }
  }, [t]);

  const [restoreLoading, setRestoreLoading] = useState(false);
  const restoreInputRef = useRef<HTMLInputElement>(null);

  const handleRestore = useCallback(
    async (file: File) => {
      setRestoreLoading(true);
      try {
        const summary = await importAdminBackupJson(file);
        toast.success(
          t("backoffice.apiPage.restoreSuccess", {
            defaultValue: "Restauration effectuée : {{services}} service(s), {{categories}} catégorie(s).",
            services: summary.servicesImported,
            categories: summary.categoriesCreated,
          })
        );
      } catch (e) {
        toast.error(e instanceof ApiError ? e.message : t("backoffice.apiPage.backupError"));
      } finally {
        setRestoreLoading(false);
        if (restoreInputRef.current) restoreInputRef.current.value = "";
      }
    },
    [t]
  );

  const handleCopyRevealed = async () => {
    if (!revealed?.key) return;
    // navigator.clipboard is undefined on insecure origins (http:// LAN deploy) in every
    // browser — copyToClipboard falls back to execCommand there instead of throwing.
    const copied = await copyToClipboard(revealed.key);
    if (copied) toast.success(t("backoffice.apiPage.copiedToast"));
    else toast.error(t("auth.errorGeneric"));
  };

  return (
    <BackOfficeLayout>
      <div className="space-y-8">
        <div>
          <h1 className="font-display text-2xl font-bold text-foreground">{t("backoffice.apiPage.title")}</h1>
          <p className="text-sm text-muted-foreground">{t("backoffice.apiPage.subtitle")}</p>
        </div>

        {error ? (
          <p className="text-sm text-destructive">{t("backoffice.apiPage.loadError")}</p>
        ) : null}

        <section className="space-y-4">
          <Card className="shadow-card">
            <CardHeader className="flex flex-row flex-wrap items-center justify-between gap-4 space-y-0 border-b border-border pb-4">
              <div>
                <CardTitle className="font-display text-base">{t("backoffice.apiPage.keysSectionTitle")}</CardTitle>
                <CardDescription>{t("backoffice.apiPage.keysCardHint")}</CardDescription>
              </div>
              <Button type="button" className="gap-2 gradient-hero border-0 text-primary-foreground hover:opacity-90" onClick={() => setGenerateOpen(true)}>
                <KeyRound className="h-4 w-4" aria-hidden />
                {t("backoffice.apiPage.generateBtn")}
              </Button>
            </CardHeader>
            <CardContent className="pt-6">
              {isLoading ? (
                <div className="flex justify-center py-10 text-muted-foreground">
                  <Loader2 className="h-8 w-8 animate-spin" aria-hidden />
                </div>
              ) : activeKeys.length === 0 ? (
                <p className="py-6 text-center text-sm text-muted-foreground">{t("backoffice.apiPage.emptyKeys")}</p>
              ) : (
                <div className="overflow-hidden rounded-lg border border-border">
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>{t("backoffice.apiPage.keysColName")}</TableHead>
                        <TableHead>{t("backoffice.apiPage.keysColCreated")}</TableHead>
                        <TableHead>{t("backoffice.apiPage.keysColKey")}</TableHead>
                        <TableHead className="w-[120px] text-right">{t("backoffice.apiPage.keysColActions")}</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {paginatedData.map((row) => (
                        <TableRow key={row.id}>
                          <TableCell className="font-medium">{row.name}</TableCell>
                          <TableCell className="text-muted-foreground">{formatDate(row.createdAt, locale)}</TableCell>
                          <TableCell>
                            <code className="rounded bg-muted px-2 py-1 text-xs">{row.maskedKey}</code>
                          </TableCell>
                          <TableCell className="text-right">
                            <Button
                              type="button"
                              variant="ghost"
                              size="sm"
                              className="text-destructive hover:bg-destructive/10 hover:text-destructive"
                              onClick={() => setRevokeTarget(row)}
                            >
                              <Trash2 className="mr-1 h-4 w-4" aria-hidden />
                              {t("backoffice.apiPage.revoke")}
                            </Button>
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                  {totalPages > 1 ? (
                    <div className="mt-4 border-t border-gray-100 px-4 pt-4 pb-2 dark:border-gray-800">
                      <Pagination
                        className="border-t-0 bg-transparent"
                        currentPage={page}
                        totalPages={totalPages}
                        onPageChange={setCurrentPage}
                      />
                    </div>
                  ) : null}
                </div>
              )}
            </CardContent>
          </Card>
        </section>

        <section className="space-y-4">
          <h2 className="font-display text-lg font-semibold text-foreground">{t("backoffice.apiPage.backupSectionTitle")}</h2>
          <Card className="shadow-card">
            <CardHeader>
              <CardTitle className="font-display text-base">{t("backoffice.apiPage.backupCardTitle")}</CardTitle>
              <CardDescription>{t("backoffice.apiPage.backupNote")}</CardDescription>
            </CardHeader>
            <CardContent className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
              <Button type="button" variant="outline" className="shrink-0 gap-2" disabled={backupLoading} onClick={() => void handleBackupDownload()}>
                {backupLoading ? <Loader2 className="h-4 w-4 animate-spin" aria-hidden /> : null}
                {t("backoffice.apiPage.backupDownload")}
              </Button>
              <input
                ref={restoreInputRef}
                type="file"
                accept="application/json,.json"
                className="hidden"
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  if (file) void handleRestore(file);
                }}
              />
              <Button
                type="button"
                variant="outline"
                className="shrink-0 gap-2"
                disabled={restoreLoading}
                onClick={() => restoreInputRef.current?.click()}
              >
                {restoreLoading ? (
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden />
                ) : (
                  <Upload className="h-4 w-4" aria-hidden />
                )}
                {t("backoffice.apiPage.restoreButton", { defaultValue: "Restaurer une sauvegarde" })}
              </Button>
            </CardContent>
          </Card>
        </section>
      </div>

      <Dialog open={generateOpen} onOpenChange={setGenerateOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{t("backoffice.apiPage.generateModalTitle")}</DialogTitle>
            <DialogDescription>{t("backoffice.apiPage.generateModalDescription")}</DialogDescription>
          </DialogHeader>
          <div className="space-y-2 py-2">
            <Label htmlFor="api-key-name">{t("backoffice.apiPage.generateNameLabel")}</Label>
            <Input
              id="api-key-name"
              value={newKeyName}
              onChange={(e) => setNewKeyName(e.target.value)}
              placeholder={t("backoffice.apiPage.generateNamePlaceholder")}
              maxLength={200}
            />
          </div>
          <DialogFooter>
            <Button type="button" variant="outline" onClick={() => setGenerateOpen(false)}>
              {t("backoffice.apiPage.generateCancel")}
            </Button>
            <Button
              type="button"
              disabled={!newKeyName.trim() || createMutation.isPending}
              onClick={() => createMutation.mutate(newKeyName.trim())}
            >
              {createMutation.isPending ? <Loader2 className="h-4 w-4 animate-spin" /> : null}
              {t("backoffice.apiPage.generateSubmit")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Dialog
        open={revealOpen}
        onOpenChange={(open) => {
          setRevealOpen(open);
          if (!open) setRevealed(null);
        }}
      >
        <DialogContent className="max-w-lg">
          <DialogHeader>
            <DialogTitle>{t("backoffice.apiPage.revealedTitle")}</DialogTitle>
            <DialogDescription>{t("backoffice.apiPage.revealedHint")}</DialogDescription>
          </DialogHeader>
          {revealed?.key ? (
            <div className="space-y-3">
              <div className="rounded-lg border border-border bg-muted/50 p-3">
                <code className="block break-all text-sm font-mono">{revealed.key}</code>
              </div>
              <Button type="button" variant="outline" className="w-full gap-2" onClick={() => void handleCopyRevealed()}>
                <Copy className="h-4 w-4" aria-hidden />
                {t("backoffice.apiPage.copyBtn")}
              </Button>
            </div>
          ) : null}
          <DialogFooter>
            <Button type="button" onClick={() => setRevealOpen(false)}>
              {t("backoffice.apiPage.closeReveal")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <AlertDialog open={revokeTarget != null} onOpenChange={(open) => !open && setRevokeTarget(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{t("backoffice.apiPage.revokeTitle")}</AlertDialogTitle>
            <AlertDialogDescription>{t("backoffice.apiPage.revokeDescription")}</AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>{t("backoffice.apiPage.revokeCancel")}</AlertDialogCancel>
            <Button
              type="button"
              variant="destructive"
              disabled={deleteMutation.isPending || !revokeTarget}
              onClick={() => {
                if (revokeTarget) deleteMutation.mutate(revokeTarget.id);
              }}
            >
              {deleteMutation.isPending ? <Loader2 className="h-4 w-4 animate-spin" aria-hidden /> : null}
              {t("backoffice.apiPage.revokeConfirm")}
            </Button>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </BackOfficeLayout>
  );
}
