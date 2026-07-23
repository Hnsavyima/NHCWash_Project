import { useCallback, useEffect, useMemo, useState } from "react";
import { RotateCcw, Trash2 } from "lucide-react";
import { useTranslation } from "react-i18next";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Switch } from "@/components/ui/switch";
import { Textarea } from "@/components/ui/textarea";
import { Avatar, AvatarFallback } from "@/components/ui/avatar";
import { Badge } from "@/components/ui/badge";
import { toast } from "@/components/ui/sonner";
import { Pagination } from "@/components/ui/pagination";
import { useAuth } from "@/auth/AuthContext";
import { ApiError } from "@/lib/api";
import {
  deleteAdminUserSoft,
  getAdminUsers,
  patchAdminUserActive,
  postAdminUserRestore,
  type AdminUserRowDto,
} from "@/services/adminUsers";

function normalizeRow(u: AdminUserRowDto): AdminUserRowDto {
  return {
    ...u,
    isDeleted: Boolean(u.isDeleted) || Boolean(u.deletedAt),
  };
}

function initials(u: AdminUserRowDto) {
  return `${u.firstName?.[0] ?? ""}${u.lastName?.[0] ?? ""}`.toUpperCase() || "?";
}

function displayRole(roles: string[] | undefined): string {
  const r = roles?.[0] ?? "";
  if (r.includes("ADMIN")) return "Admin";
  if (r.includes("EMPLOYEE")) return "Employee";
  if (r.includes("CLIENT")) return "Client";
  return r.replace(/^ROLE_/, "") || "—";
}

function roleBadgeVariant(roleLabel: string): "default" | "secondary" | "outline" {
  if (roleLabel === "Admin") return "default";
  if (roleLabel === "Employee") return "secondary";
  return "outline";
}

export default function UsersManagement() {
  const { t } = useTranslation();
  const { user: currentUser } = useAuth();
  const [users, setUsers] = useState<AdminUserRowDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [suspendDialogUserId, setSuspendDialogUserId] = useState<number | null>(null);
  const [suspendReasonDraft, setSuspendReasonDraft] = useState("");
  const [currentPage, setCurrentPage] = useState(1);

  const load = useCallback(async () => {
    setError(null);
    setLoading(true);
    try {
      const data = await getAdminUsers();
      setUsers(data.map(normalizeRow));
    } catch (e) {
      setError(e instanceof ApiError ? e.message : "Impossible de charger les utilisateurs.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const filteredData = useMemo(
    () => users.filter((u) => currentUser == null || u.id !== currentUser.id),
    [users, currentUser?.id],
  );

  useEffect(() => {
    setCurrentPage(1);
  }, [filteredData.length, currentUser?.id]);

  const ITEMS_PER_PAGE = 10;
  const totalPages = Math.ceil(filteredData.length / ITEMS_PER_PAGE);
  const page = Math.max(1, Math.min(currentPage, totalPages || 1));
  const paginatedData = filteredData.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  const suspensionTemplates = useMemo(
    () => [
      {
        key: "unpaid",
        label: t("suspension.quickReplies.unpaid"),
        text: t("suspension.quickReplies.unpaidText"),
      },
      {
        key: "fraud",
        label: t("suspension.quickReplies.fraud"),
        text: t("suspension.quickReplies.fraudText"),
      },
      {
        key: "tos",
        label: t("suspension.quickReplies.tos"),
        text: t("suspension.quickReplies.tosText"),
      },
    ],
    [t],
  );

  const setActive = async (id: number, active: boolean, reason?: string | null) => {
    setBusyId(id);
    try {
      const updated = await patchAdminUserActive(id, active, reason);
      setUsers((prev) => prev.map((u) => (u.id === id ? normalizeRow(updated) : u)));
      toast.success(t("toast.userStatusUpdated"));
    } catch (e) {
      const msg = e instanceof ApiError ? e.message : t("toast.updateFailed", { defaultValue: "Mise à jour impossible." });
      setError(msg);
      toast.error(msg);
    } finally {
      setBusyId(null);
    }
  };

  const softDelete = async (id: number) => {
    setBusyId(id);
    try {
      const updated = await deleteAdminUserSoft(id);
      setUsers((prev) => prev.map((u) => (u.id === id ? normalizeRow(updated) : u)));
      toast.success(t("toast.userSoftDeleted"));
    } catch (e) {
      const msg = e instanceof ApiError ? e.message : "Archivage impossible.";
      setError(msg);
      toast.error(msg);
    } finally {
      setBusyId(null);
    }
  };

  /** `POST /api/admin/users/{id}/restore` — server returns active + cleared deleted flags; merge into table state. */
  const restore = async (id: number) => {
    setBusyId(id);
    try {
      const updated = await postAdminUserRestore(id);
      setUsers((prev) =>
        prev.map((u) => (u.id === id ? normalizeRow({ ...updated, active: true, isDeleted: false }) : u)),
      );
      toast.success(t("toast.userRestored"));
    } catch (e) {
      const msg = e instanceof ApiError ? e.message : "Restauration impossible.";
      setError(msg);
      toast.error(msg);
    } finally {
      setBusyId(null);
    }
  };

  const confirmSuspend = async () => {
    if (suspendDialogUserId == null) return;
    const id = suspendDialogUserId;
    const reason = suspendReasonDraft;
    setSuspendDialogUserId(null);
    setSuspendReasonDraft("");
    await setActive(id, false, reason);
  };

  return (
    <BackOfficeLayout>
      <Dialog
        open={suspendDialogUserId != null}
        onOpenChange={(open) => {
          if (!open) {
            setSuspendDialogUserId(null);
            setSuspendReasonDraft("");
          }
        }}
      >
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>{t("suspension.adminDialogTitle")}</DialogTitle>
            <DialogDescription>{t("suspension.adminDialogDescription")}</DialogDescription>
          </DialogHeader>
          <div className="mb-4">
            <p className="mb-2 text-xs font-medium text-gray-500 dark:text-gray-400">{t("suspension.quickRepliesTitle")}</p>
            <div className="flex flex-wrap gap-2">
              {suspensionTemplates.map((tpl) => (
                <button
                  key={tpl.key}
                  type="button"
                  onClick={() => setSuspendReasonDraft(tpl.text)}
                  className="inline-flex items-center rounded-full border border-blue-200 bg-blue-50 px-2.5 py-1 text-xs font-semibold text-blue-600 transition-colors hover:bg-blue-100 dark:border-blue-800 dark:bg-blue-900/30 dark:text-blue-400 dark:hover:bg-blue-800/50"
                >
                  {tpl.label}
                </button>
              ))}
            </div>
          </div>
          <Textarea
            value={suspendReasonDraft}
            onChange={(e) => setSuspendReasonDraft(e.target.value)}
            placeholder={t("suspension.adminReasonPlaceholder")}
            rows={4}
            className="resize-y"
          />
          <DialogFooter className="gap-2 sm:gap-0">
            <Button
              type="button"
              variant="outline"
              onClick={() => {
                setSuspendDialogUserId(null);
                setSuspendReasonDraft("");
              }}
            >
              Annuler
            </Button>
            <Button type="button" variant="destructive" onClick={() => void confirmSuspend()}>
              Désactiver
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <div className="space-y-6">
        <div>
          <h1 className="font-display text-2xl font-bold text-foreground">Gestion des utilisateurs</h1>
          <p className="text-sm text-muted-foreground">Gestion des comptes utilisateurs et de leur accès.</p>
        </div>

        <DataFetchState loading={loading} error={error} empty={!loading && !error && filteredData.length === 0}>
          <div className="overflow-hidden rounded-xl border border-border bg-card shadow-card">
            <div className="overflow-x-auto">
              <table className="w-full min-w-[720px] text-left text-sm">
                <thead>
                  <tr className="border-b border-border bg-muted/40 text-xs font-medium uppercase tracking-wider text-muted-foreground">
                    <th className="px-6 py-3">Utilisateur</th>
                    <th className="px-6 py-3">Email</th>
                    <th className="px-6 py-3">Rôle</th>
                    <th className="px-6 py-3">Statut</th>
                    <th className="px-6 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {paginatedData.map((u) => {
                    const roleLabel = displayRole(u.roles);
                    const busy = busyId === u.id;
                    const deleted = u.isDeleted;
                    return (
                      <tr key={u.id} className="transition-colors hover:bg-muted/30">
                        <td className="px-6 py-4">
                          <div className="flex items-center gap-3">
                            <Avatar className="h-9 w-9">
                              <AvatarFallback className="bg-primary/10 text-xs font-semibold text-primary">
                                {initials(u)}
                              </AvatarFallback>
                            </Avatar>
                            <div>
                              <p className="font-medium text-foreground">
                                {u.firstName} {u.lastName}
                              </p>
                              <p className="text-xs text-muted-foreground">ID · {u.id}</p>
                            </div>
                          </div>
                        </td>
                        <td className="px-6 py-4 text-muted-foreground">{u.email}</td>
                        <td className="px-6 py-4">
                          <Badge variant={roleBadgeVariant(roleLabel)}>{roleLabel}</Badge>
                        </td>
                        <td className="px-6 py-4">
                          {deleted ? (
                            <Badge variant="destructive">{t("backoffice.userManagement.statusDeleted")}</Badge>
                          ) : u.active ? (
                            <Badge className="bg-success/15 text-success hover:bg-success/20">
                              {t("backoffice.userManagement.statusActive")}
                            </Badge>
                          ) : (
                            <Badge variant="secondary">{t("backoffice.userManagement.statusInactive")}</Badge>
                          )}
                        </td>
                        <td className="px-6 py-4">
                          <div className="flex items-center justify-end gap-3">
                            {deleted ? (
                              <Button
                                type="button"
                                variant="outline"
                                size="icon"
                                className="shrink-0 text-muted-foreground hover:text-foreground"
                                disabled={busy}
                                onClick={() => void restore(u.id)}
                                aria-label={t("backoffice.userManagement.restoreAria")}
                              >
                                <RotateCcw className="h-4 w-4" />
                              </Button>
                            ) : (
                              <>
                                <Switch
                                  checked={u.active}
                                  disabled={busy}
                                  onCheckedChange={(c) => {
                                    if (c) {
                                      void setActive(u.id, true);
                                    } else {
                                      setSuspendReasonDraft("");
                                      setSuspendDialogUserId(u.id);
                                    }
                                  }}
                                  aria-label={t("backoffice.userManagement.toggleActiveAria")}
                                />
                                <Button
                                  type="button"
                                  variant="ghost"
                                  size="icon"
                                  className="text-muted-foreground hover:text-destructive"
                                  disabled={busy}
                                  onClick={() => void softDelete(u.id)}
                                  aria-label={t("backoffice.userManagement.archiveAria")}
                                >
                                  <Trash2 className="h-4 w-4" />
                                </Button>
                              </>
                            )}
                          </div>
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
