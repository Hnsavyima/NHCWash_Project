import { useCallback, useEffect, useMemo, useState } from "react";
import { KeyRound, Loader2, Pencil, RotateCcw, Trash2, UserPlus } from "lucide-react";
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
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Switch } from "@/components/ui/switch";
import { Textarea } from "@/components/ui/textarea";
import { Avatar, AvatarFallback } from "@/components/ui/avatar";
import { Badge } from "@/components/ui/badge";
import { toast } from "@/components/ui/sonner";
import { Pagination } from "@/components/ui/pagination";
import { useAuth } from "@/auth/AuthContext";
import { ApiError } from "@/lib/api";
import {
  createAdminUser,
  deleteAdminUserSoft,
  getAdminUsers,
  patchAdminUserActive,
  postAdminUserRestore,
  resetAdminUserPassword,
  updateAdminUser,
  type AdminUserRowDto,
} from "@/services/adminUsers";
import {
  validateAdminUserForm,
  type AdminUserFormErrors,
  type AdminUserFormValues,
} from "@/lib/adminUserForm";

const LANGUAGE_OPTIONS = ["FR", "EN", "NL", "DE"] as const;
const SUB_ROLE_OPTIONS = ["RECEPTION", "LIVRAISON"] as const;
const EMPTY_FORM: AdminUserFormValues = {
  firstName: "",
  lastName: "",
  email: "",
  phone: "",
  preferredLanguage: "FR",
  role: "CLIENT",
  subRole: "",
};

/** True when a listed user carries the EMPLOYEE authority. */
function isEmployeeRow(u: AdminUserRowDto): boolean {
  return (u.roles ?? []).some((r) => r.toUpperCase().replace(/^ROLE_/, "") === "EMPLOYEE");
}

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

  // --- Create / edit / reset-password (A1) ---
  const [createOpen, setCreateOpen] = useState(false);
  const [createForm, setCreateForm] = useState<AdminUserFormValues>(EMPTY_FORM);
  const [createErrors, setCreateErrors] = useState<AdminUserFormErrors>({});
  const [createSubmitting, setCreateSubmitting] = useState(false);

  const [editUser, setEditUser] = useState<AdminUserRowDto | null>(null);
  const [editForm, setEditForm] = useState<AdminUserFormValues>(EMPTY_FORM);
  const [editErrors, setEditErrors] = useState<AdminUserFormErrors>({});
  const [editSubmitting, setEditSubmitting] = useState(false);

  const [resetTarget, setResetTarget] = useState<AdminUserRowDto | null>(null);
  const [resetSubmitting, setResetSubmitting] = useState(false);

  const fieldError = (code: "required" | "email" | "phone" | undefined): string | null =>
    code === "email"
      ? t("backoffice.userManagement.errEmail")
      : code === "phone"
        ? t("backoffice.userManagement.errPhone")
        : code === "required"
          ? t("backoffice.userManagement.errRequired")
          : null;

  const openCreate = () => {
    setCreateForm(EMPTY_FORM);
    setCreateErrors({});
    setCreateOpen(true);
  };

  const submitCreate = async () => {
    const errors = validateAdminUserForm(createForm, { requireEmail: true, requirePhone: true });
    setCreateErrors(errors);
    if (Object.keys(errors).length > 0) return;
    setCreateSubmitting(true);
    try {
      const created = await createAdminUser({
        firstName: createForm.firstName,
        lastName: createForm.lastName,
        email: createForm.email,
        phone: createForm.phone,
        preferredLanguage: createForm.preferredLanguage,
        role: createForm.role,
        subRole: createForm.role === "EMPLOYEE" ? createForm.subRole || undefined : undefined,
      });
      setUsers((prev) => [normalizeRow(created), ...prev]);
      toast.success(t("backoffice.userManagement.createSuccess"));
      setCreateOpen(false);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.userManagement.createError"));
    } finally {
      setCreateSubmitting(false);
    }
  };

  const openEdit = (u: AdminUserRowDto) => {
    const employee = isEmployeeRow(u);
    setEditUser(u);
    setEditForm({
      firstName: u.firstName ?? "",
      lastName: u.lastName ?? "",
      email: u.email ?? "",
      phone: u.phone ?? "",
      preferredLanguage: (u.preferredLanguage ?? "FR").toUpperCase(),
      role: employee ? "EMPLOYEE" : "CLIENT",
      subRole: (u.subRole as "RECEPTION" | "LIVRAISON" | null) ?? "",
    });
    setEditErrors({});
  };

  const submitEdit = async () => {
    if (!editUser) return;
    const errors = validateAdminUserForm(editForm, { requireEmail: false, requirePhone: false });
    setEditErrors(errors);
    if (Object.keys(errors).length > 0) return;
    setEditSubmitting(true);
    try {
      const updated = await updateAdminUser(editUser.id, {
        firstName: editForm.firstName,
        lastName: editForm.lastName,
        phone: editForm.phone,
        preferredLanguage: editForm.preferredLanguage,
        subRole: editForm.role === "EMPLOYEE" ? editForm.subRole || undefined : undefined,
      });
      setUsers((prev) => prev.map((u) => (u.id === editUser.id ? normalizeRow(updated) : u)));
      toast.success(t("backoffice.userManagement.editSuccess"));
      setEditUser(null);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.userManagement.editError"));
    } finally {
      setEditSubmitting(false);
    }
  };

  const confirmReset = async () => {
    if (!resetTarget) return;
    setResetSubmitting(true);
    try {
      await resetAdminUserPassword(resetTarget.id);
      toast.success(t("backoffice.userManagement.resetSuccess"));
      setResetTarget(null);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : t("backoffice.userManagement.resetError"));
    } finally {
      setResetSubmitting(false);
    }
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

      {/* Create account */}
      <Dialog open={createOpen} onOpenChange={(open) => !createSubmitting && setCreateOpen(open)}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>{t("backoffice.userManagement.createTitle")}</DialogTitle>
            <DialogDescription>{t("backoffice.userManagement.createDescription")}</DialogDescription>
          </DialogHeader>
          <div className="grid gap-4 py-2">
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1.5">
                <Label htmlFor="create-first">{t("backoffice.userManagement.firstName")}</Label>
                <Input
                  id="create-first"
                  value={createForm.firstName}
                  onChange={(e) => setCreateForm((f) => ({ ...f, firstName: e.target.value }))}
                />
                {fieldError(createErrors.firstName) && (
                  <p className="text-xs text-destructive">{fieldError(createErrors.firstName)}</p>
                )}
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="create-last">{t("backoffice.userManagement.lastName")}</Label>
                <Input
                  id="create-last"
                  value={createForm.lastName}
                  onChange={(e) => setCreateForm((f) => ({ ...f, lastName: e.target.value }))}
                />
                {fieldError(createErrors.lastName) && (
                  <p className="text-xs text-destructive">{fieldError(createErrors.lastName)}</p>
                )}
              </div>
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="create-email">{t("backoffice.userManagement.email")}</Label>
              <Input
                id="create-email"
                type="email"
                value={createForm.email}
                onChange={(e) => setCreateForm((f) => ({ ...f, email: e.target.value }))}
              />
              {fieldError(createErrors.email) && (
                <p className="text-xs text-destructive">{fieldError(createErrors.email)}</p>
              )}
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="create-phone">{t("backoffice.userManagement.phone")}</Label>
              <Input
                id="create-phone"
                type="tel"
                value={createForm.phone}
                onChange={(e) => setCreateForm((f) => ({ ...f, phone: e.target.value }))}
              />
              {fieldError(createErrors.phone) && (
                <p className="text-xs text-destructive">{fieldError(createErrors.phone)}</p>
              )}
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="create-lang">{t("backoffice.userManagement.language")}</Label>
              <Select
                value={createForm.preferredLanguage}
                onValueChange={(v) => setCreateForm((f) => ({ ...f, preferredLanguage: v }))}
              >
                <SelectTrigger id="create-lang">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {LANGUAGE_OPTIONS.map((l) => (
                    <SelectItem key={l} value={l}>
                      {l}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="create-role">{t("backoffice.userManagement.roleLabel")}</Label>
              <Select
                value={createForm.role}
                onValueChange={(v) =>
                  setCreateForm((f) => ({
                    ...f,
                    role: v as "CLIENT" | "EMPLOYEE",
                    subRole: v === "EMPLOYEE" ? f.subRole : "",
                  }))
                }
              >
                <SelectTrigger id="create-role">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="CLIENT">{t("backoffice.userManagement.roleClient")}</SelectItem>
                  <SelectItem value="EMPLOYEE">{t("backoffice.userManagement.roleEmployee")}</SelectItem>
                </SelectContent>
              </Select>
            </div>
            {createForm.role === "EMPLOYEE" && (
              <div className="space-y-1.5">
                <Label htmlFor="create-subrole">{t("backoffice.userManagement.subRoleLabel")}</Label>
                <Select
                  value={createForm.subRole}
                  onValueChange={(v) => setCreateForm((f) => ({ ...f, subRole: v as "RECEPTION" | "LIVRAISON" }))}
                >
                  <SelectTrigger id="create-subrole">
                    <SelectValue placeholder={t("backoffice.userManagement.subRolePlaceholder")} />
                  </SelectTrigger>
                  <SelectContent>
                    {SUB_ROLE_OPTIONS.map((s) => (
                      <SelectItem key={s} value={s}>
                        {t(`backoffice.userManagement.subRole_${s}`)}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
                {fieldError(createErrors.subRole) && (
                  <p className="text-xs text-destructive">{fieldError(createErrors.subRole)}</p>
                )}
              </div>
            )}
            <p className="text-xs text-muted-foreground">{t("backoffice.userManagement.passwordEmailHint")}</p>
          </div>
          <DialogFooter className="gap-2 sm:gap-0">
            <Button type="button" variant="outline" disabled={createSubmitting} onClick={() => setCreateOpen(false)}>
              {t("backoffice.userManagement.cancel")}
            </Button>
            <Button type="button" disabled={createSubmitting} onClick={() => void submitCreate()}>
              {createSubmitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" aria-hidden />}
              {t("backoffice.userManagement.createConfirm")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Edit account */}
      <Dialog open={editUser != null} onOpenChange={(open) => !editSubmitting && !open && setEditUser(null)}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>{t("backoffice.userManagement.editTitle")}</DialogTitle>
            <DialogDescription>{t("backoffice.userManagement.editDescription")}</DialogDescription>
          </DialogHeader>
          <div className="grid gap-4 py-2">
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1.5">
                <Label htmlFor="edit-first">{t("backoffice.userManagement.firstName")}</Label>
                <Input
                  id="edit-first"
                  value={editForm.firstName}
                  onChange={(e) => setEditForm((f) => ({ ...f, firstName: e.target.value }))}
                />
                {fieldError(editErrors.firstName) && (
                  <p className="text-xs text-destructive">{fieldError(editErrors.firstName)}</p>
                )}
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="edit-last">{t("backoffice.userManagement.lastName")}</Label>
                <Input
                  id="edit-last"
                  value={editForm.lastName}
                  onChange={(e) => setEditForm((f) => ({ ...f, lastName: e.target.value }))}
                />
                {fieldError(editErrors.lastName) && (
                  <p className="text-xs text-destructive">{fieldError(editErrors.lastName)}</p>
                )}
              </div>
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="edit-email">{t("backoffice.userManagement.email")}</Label>
              <Input id="edit-email" value={editForm.email} readOnly disabled className="bg-muted" />
              <p className="text-xs text-muted-foreground">{t("backoffice.userManagement.emailReadonly")}</p>
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="edit-phone">{t("backoffice.userManagement.phoneOptional")}</Label>
              <Input
                id="edit-phone"
                type="tel"
                value={editForm.phone}
                onChange={(e) => setEditForm((f) => ({ ...f, phone: e.target.value }))}
              />
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="edit-lang">{t("backoffice.userManagement.language")}</Label>
              <Select
                value={editForm.preferredLanguage}
                onValueChange={(v) => setEditForm((f) => ({ ...f, preferredLanguage: v }))}
              >
                <SelectTrigger id="edit-lang">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {LANGUAGE_OPTIONS.map((l) => (
                    <SelectItem key={l} value={l}>
                      {l}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            {editForm.role === "EMPLOYEE" && (
              <div className="space-y-1.5">
                <Label htmlFor="edit-subrole">{t("backoffice.userManagement.subRoleLabel")}</Label>
                <Select
                  value={editForm.subRole || undefined}
                  onValueChange={(v) => setEditForm((f) => ({ ...f, subRole: v as "RECEPTION" | "LIVRAISON" }))}
                >
                  <SelectTrigger id="edit-subrole">
                    <SelectValue placeholder={t("backoffice.userManagement.subRolePlaceholder")} />
                  </SelectTrigger>
                  <SelectContent>
                    {SUB_ROLE_OPTIONS.map((s) => (
                      <SelectItem key={s} value={s}>
                        {t(`backoffice.userManagement.subRole_${s}`)}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            )}
          </div>
          <DialogFooter className="gap-2 sm:gap-0">
            <Button type="button" variant="outline" disabled={editSubmitting} onClick={() => setEditUser(null)}>
              {t("backoffice.userManagement.cancel")}
            </Button>
            <Button type="button" disabled={editSubmitting} onClick={() => void submitEdit()}>
              {editSubmitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" aria-hidden />}
              {t("backoffice.userManagement.editConfirm")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Reset password confirm */}
      <Dialog open={resetTarget != null} onOpenChange={(open) => !resetSubmitting && !open && setResetTarget(null)}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>{t("backoffice.userManagement.resetTitle")}</DialogTitle>
            <DialogDescription>
              {resetTarget
                ? t("backoffice.userManagement.resetDescription", {
                    name: `${resetTarget.firstName} ${resetTarget.lastName}`.trim(),
                    email: resetTarget.email,
                  })
                : null}
            </DialogDescription>
          </DialogHeader>
          <DialogFooter className="gap-2 sm:gap-0">
            <Button type="button" variant="outline" disabled={resetSubmitting} onClick={() => setResetTarget(null)}>
              {t("backoffice.userManagement.cancel")}
            </Button>
            <Button type="button" disabled={resetSubmitting} onClick={() => void confirmReset()}>
              {resetSubmitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" aria-hidden />}
              {t("backoffice.userManagement.resetConfirm")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <div className="space-y-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div>
            <h1 className="font-display text-2xl font-bold text-foreground">Gestion des utilisateurs</h1>
            <p className="text-sm text-muted-foreground">Gestion des comptes utilisateurs et de leur accès.</p>
          </div>
          <Button type="button" className="shrink-0 gap-2" onClick={openCreate}>
            <UserPlus className="h-4 w-4" aria-hidden />
            {t("backoffice.userManagement.createButton")}
          </Button>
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
                          <div className="flex flex-wrap items-center gap-1.5">
                            <Badge variant={roleBadgeVariant(roleLabel)}>{roleLabel}</Badge>
                            {u.subRole && (
                              <Badge variant="outline">
                                {t(`backoffice.userManagement.subRole_${u.subRole}`, { defaultValue: u.subRole })}
                              </Badge>
                            )}
                          </div>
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
                                  className="text-muted-foreground hover:text-foreground"
                                  disabled={busy}
                                  onClick={() => openEdit(u)}
                                  aria-label={t("backoffice.userManagement.editAria")}
                                >
                                  <Pencil className="h-4 w-4" />
                                </Button>
                                <Button
                                  type="button"
                                  variant="ghost"
                                  size="icon"
                                  className="text-muted-foreground hover:text-foreground"
                                  disabled={busy}
                                  onClick={() => setResetTarget(u)}
                                  aria-label={t("backoffice.userManagement.resetAria")}
                                >
                                  <KeyRound className="h-4 w-4" />
                                </Button>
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
