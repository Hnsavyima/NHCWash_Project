import { useEffect, useRef, useState } from "react";
import { Camera, MapPin, Plus, Check, Trash2, KeyRound, UserX, Download } from "lucide-react";
import { useLocation, useNavigate } from "react-router-dom";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useTranslation } from "react-i18next";
import ClientLayout from "@/components/layouts/ClientLayout";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "@/components/ui/sonner";
import { deleteMyAccount, deleteMyAvatar, exportMyData, getMe, patchMyAvatar, patchMyPassword } from "@/services/users";
import { createAddress, deleteAddress, getAddresses, setDefaultAddress } from "@/services/addresses";
import { formatAddressLine } from "@/types";
import { useAuth } from "@/auth/AuthContext";
import { isStaff } from "@/auth/roles";
import { ApiError } from "@/lib/api";
import { resolveAvatarUrl } from "@/lib/avatarUrl";
import { PersonalInfoForm } from "@/components/profile/PersonalInfoForm";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";

const ProfilePage = () => {
  const { t } = useTranslation();
  const { refreshUser, logout } = useAuth();
  const qc = useQueryClient();
  const navigate = useNavigate();
  const { pathname } = useLocation();

  const { data: user, isLoading: loadingUser, error: userError } = useQuery({
    queryKey: ["me"],
    queryFn: getMe,
  });

  const staffUser = isStaff(user?.roles);

  useEffect(() => {
    if (!user) return;
    if (pathname === "/dashboard/profile" && staffUser) {
      navigate("/backoffice/profile", { replace: true });
    } else if (pathname === "/backoffice/profile" && !staffUser) {
      navigate("/dashboard/profile", { replace: true });
    }
  }, [user, staffUser, pathname, navigate]);

  const { data: addresses = [], isLoading: loadingAddr, error: addrError } = useQuery({
    queryKey: ["addresses"],
    queryFn: getAddresses,
    enabled: !!user && !staffUser,
  });

  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [passwordMsg, setPasswordMsg] = useState<string | null>(null);
  const [passwordMsgTone, setPasswordMsgTone] = useState<"muted" | "success" | "destructive">("muted");

  const passwordMut = useMutation({
    mutationFn: () => patchMyPassword({ currentPassword, newPassword }),
    onSuccess: () => {
      setPasswordMsg(t("profile.passwordSuccessPlaceholder"));
      setPasswordMsgTone("success");
      setCurrentPassword("");
      setNewPassword("");
      setConfirmPassword("");
    },
    onError: (e) => {
      if (e instanceof ApiError && (e.status === 404 || e.status === 405)) {
        setPasswordMsgTone("muted");
        setPasswordMsg(t("profile.passwordApiSoon"));
      } else {
        setPasswordMsgTone("destructive");
        if (e instanceof ApiError) {
          setPasswordMsg(e.message);
        } else {
          setPasswordMsg(t("profile.passwordError"));
        }
      }
    },
  });

  const handleChangePassword = (e: React.FormEvent) => {
    e.preventDefault();
    setPasswordMsg(null);
    setPasswordMsgTone("muted");
    if (newPassword.length < 8) {
      setPasswordMsg(t("profile.passwordTooShort"));
      setPasswordMsgTone("destructive");
      return;
    }
    if (newPassword !== confirmPassword) {
      setPasswordMsg(t("profile.passwordMismatch"));
      setPasswordMsgTone("destructive");
      return;
    }
    passwordMut.mutate();
  };

  const avatarInputRef = useRef<HTMLInputElement>(null);
  const [avatarPreviewUrl, setAvatarPreviewUrl] = useState<string | null>(null);
  const [avatarMsg, setAvatarMsg] = useState<string | null>(null);

  useEffect(() => {
    return () => {
      if (avatarPreviewUrl) URL.revokeObjectURL(avatarPreviewUrl);
    };
  }, [avatarPreviewUrl]);

  const avatarMut = useMutation({
    mutationFn: (file: File) => patchMyAvatar(file),
    onSuccess: async () => {
      setAvatarMsg(null);
      setAvatarPreviewUrl((old) => {
        if (old) URL.revokeObjectURL(old);
        return null;
      });
      await qc.invalidateQueries({ queryKey: ["me"] });
      await refreshUser();
    },
    onError: (e) => {
      setAvatarMsg(e instanceof ApiError ? e.message : t("profile.photoError"));
      setAvatarPreviewUrl((old) => {
        if (old) URL.revokeObjectURL(old);
        return null;
      });
    },
  });

  const avatarDeleteMut = useMutation({
    mutationFn: () => deleteMyAvatar(),
    onSuccess: async () => {
      setAvatarMsg(null);
      setAvatarPreviewUrl((old) => {
        if (old) URL.revokeObjectURL(old);
        return null;
      });
      await qc.invalidateQueries({ queryKey: ["me"] });
      await refreshUser();
    },
    onError: (e) => {
      setAvatarMsg(e instanceof ApiError ? e.message : t("profile.photoDeleteError"));
    },
  });

  const handleDeleteAvatar = () => {
    setAvatarMsg(null);
    avatarDeleteMut.mutate();
  };

  const [showNewAddress, setShowNewAddress] = useState(false);
  const [newAddr, setNewAddr] = useState({
    street: "",
    city: "",
    postalCode: "",
    country: "Belgium",
  });

  const createAddrMut = useMutation({
    mutationFn: () =>
      createAddress({
        street: newAddr.street.trim(),
        city: newAddr.city.trim(),
        postalCode: newAddr.postalCode.trim(),
        country: newAddr.country.trim(),
        defaultAddress: addresses.length === 0,
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["addresses"] });
      setShowNewAddress(false);
      setNewAddr({ street: "", city: "", postalCode: "", country: "Belgium" });
    },
  });

  const deleteMut = useMutation({
    mutationFn: (id: number) => deleteAddress(id),
    onSuccess: () => qc.invalidateQueries({ queryKey: ["addresses"] }),
  });

  const defaultMut = useMutation({
    mutationFn: (id: number) => setDefaultAddress(id),
    onSuccess: () => qc.invalidateQueries({ queryKey: ["addresses"] }),
  });

  const err = !staffUser ? addrError : null;
  const loading = loadingUser || (!staffUser && loadingAddr);

  const Layout = staffUser ? BackOfficeLayout : ClientLayout;

  const hasPersistedAvatar = Boolean(user?.avatarUrl?.trim());
  const hasAvatarDisplay = Boolean(avatarPreviewUrl || user?.avatarUrl?.trim());

  const triggerAvatarFilePicker = () => {
    if (avatarMut.isPending || avatarDeleteMut.isPending) return;
    avatarInputRef.current?.click();
  };

  const [deleteAccountOpen, setDeleteAccountOpen] = useState(false);
  const [deleteConfirmPhrase, setDeleteConfirmPhrase] = useState("");

  const deleteAccountMut = useMutation({
    mutationFn: () => deleteMyAccount(),
    onSuccess: async () => {
      setDeleteAccountOpen(false);
      setDeleteConfirmPhrase("");
      await qc.cancelQueries();
      qc.clear();
      logout();
      toast.success(t("profile.accountDeletedSuccess"));
      navigate("/login", { replace: true });
    },
    onError: (e) => {
      toast.error(e instanceof ApiError ? e.message : t("profile.accountDeletedError"));
    },
  });

  const canConfirmDelete = deleteConfirmPhrase === "SUPPRIMER";

  const exportDataMut = useMutation({
    mutationFn: () => exportMyData(),
    onSuccess: (blob) => {
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = "mes-donnees-nhcwash.json";
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
      toast.success(t("profile.exportDataSuccess", { defaultValue: "Vos données ont été téléchargées." }));
    },
    onError: (e) => {
      toast.error(e instanceof ApiError ? e.message : t("auth.errorGeneric"));
    },
  });

  return (
    <Layout>
      <div className="mx-auto max-w-2xl space-y-6">
        <div>
          <h1 className="font-display text-2xl font-bold text-foreground">{t("profile.title")}</h1>
          <p className="text-sm text-muted-foreground">
            {staffUser ? t("profile.subtitleStaff") : t("profile.subtitle")}
          </p>
        </div>

        {err && (
          <p className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-sm text-destructive">
            {(err as ApiError).message}
          </p>
        )}

        {loading && !user && <p className="text-sm text-muted-foreground">…</p>}

        {user && (
          <>
            <div className="rounded-xl border border-border bg-card p-6 shadow-card">
              <h3 className="mb-4 font-display text-base font-semibold text-foreground">{t("profile.photoTitle")}</h3>
              <input
                ref={avatarInputRef}
                type="file"
                accept="image/jpeg,image/png,image/gif,image/webp"
                className="sr-only"
                aria-required={false}
                disabled={avatarMut.isPending || avatarDeleteMut.isPending}
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  e.target.value = "";
                  if (!file || file.size === 0) return;
                  setAvatarMsg(null);
                  setAvatarPreviewUrl((old) => {
                    if (old) URL.revokeObjectURL(old);
                    return URL.createObjectURL(file);
                  });
                  avatarMut.mutate(file);
                }}
              />
              <div className="flex flex-col items-center gap-4 sm:flex-row sm:items-start">
                <div className="relative flex h-28 w-28 shrink-0 items-center justify-center overflow-hidden rounded-full border-2 border-border bg-muted/50 text-muted-foreground shadow-sm ring-offset-background">
                  {(() => {
                    const src = avatarPreviewUrl ?? resolveAvatarUrl(user.avatarUrl);
                    return src ? (
                      <img
                        src={src}
                        alt={t("profile.photoTitle")}
                        className="h-full w-full object-cover"
                      />
                    ) : (
                      <Camera className="h-10 w-10" aria-hidden />
                    );
                  })()}
                </div>
                <div className="w-full max-w-md space-y-3 text-center sm:text-left">
                  <p className="text-xs text-muted-foreground sm:text-sm">{t("profile.photoHint")}</p>
                  <div className="flex flex-wrap items-center justify-center gap-3 sm:justify-start">
                    {!hasAvatarDisplay ? (
                      <Button
                        type="button"
                        size="sm"
                        disabled={avatarMut.isPending || avatarDeleteMut.isPending}
                        onClick={triggerAvatarFilePicker}
                        className="gradient-hero border-0 text-primary-foreground shadow-sm hover:opacity-90"
                      >
                        {t("profile.photoAdd")}
                      </Button>
                    ) : (
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        disabled={avatarMut.isPending || avatarDeleteMut.isPending}
                        onClick={triggerAvatarFilePicker}
                      >
                        {t("profile.photoChange")}
                      </Button>
                    )}
                    {hasPersistedAvatar ? (
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        className="gap-1.5 text-destructive hover:bg-destructive/10 hover:text-destructive"
                        disabled={avatarMut.isPending || avatarDeleteMut.isPending}
                        onClick={handleDeleteAvatar}
                      >
                        <Trash2 className="h-4 w-4 shrink-0" aria-hidden />
                        {avatarDeleteMut.isPending ? t("profile.photoDeleting") : t("profile.photoDelete")}
                      </Button>
                    ) : null}
                  </div>
                  {avatarMut.isPending ? (
                    <p className="text-sm text-primary">{t("profile.photoUploading")}</p>
                  ) : null}
                  {avatarMsg ? (
                    <p className="text-sm text-destructive" role="alert">
                      {avatarMsg}
                    </p>
                  ) : null}
                </div>
              </div>
            </div>

            <PersonalInfoForm
              variant="controlled"
              user={user}
              isLoadingUser={loadingUser}
              fetchError={userError instanceof Error ? userError : null}
              idPrefix="profile"
            />
          </>
        )}

        {user && (
          <form
            onSubmit={handleChangePassword}
            className="rounded-xl border border-border bg-card p-6 shadow-card"
          >
            <h3 className="mb-4 flex items-center gap-2 font-display text-base font-semibold text-foreground">
              <KeyRound className="h-4 w-4 text-primary" /> {t("profile.passwordSection")}
            </h3>
            <p className="mb-4 text-sm text-muted-foreground">{t("profile.passwordHint")}</p>
            <div className="grid gap-4 sm:grid-cols-1">
              <div className="space-y-2">
                <Label htmlFor="current-password">{t("profile.currentPassword")}</Label>
                <Input
                  id="current-password"
                  type="password"
                  autoComplete="current-password"
                  value={currentPassword}
                  onChange={(e) => setCurrentPassword(e.target.value)}
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="new-password">{t("profile.newPassword")}</Label>
                <Input
                  id="new-password"
                  type="password"
                  autoComplete="new-password"
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="confirm-password">{t("profile.confirmPassword")}</Label>
                <Input
                  id="confirm-password"
                  type="password"
                  autoComplete="new-password"
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                />
              </div>
            </div>
            {passwordMsg && (
              <p
                className={`mt-3 text-sm ${
                  passwordMsgTone === "success"
                    ? "text-success"
                    : passwordMsgTone === "destructive"
                      ? "text-destructive"
                      : "text-muted-foreground"
                }`}
              >
                {passwordMsg}
              </p>
            )}
            <Button
              type="submit"
              className="mt-4 gradient-hero border-0"
              disabled={passwordMut.isPending || !currentPassword || !newPassword}
            >
              {passwordMut.isPending ? "…" : t("profile.updatePassword")}
            </Button>
          </form>
        )}

        {!staffUser && user && (
          <div className="rounded-xl border border-border bg-card p-6 shadow-card">
            <div className="mb-4 flex items-center justify-between">
              <h3 className="flex items-center gap-2 font-display text-base font-semibold text-foreground">
                <MapPin className="h-4 w-4 text-primary" /> {t("profile.myAddresses")}
              </h3>
              <Button variant="outline" size="sm" className="gap-1" onClick={() => setShowNewAddress(!showNewAddress)}>
                <Plus className="h-3 w-3" /> {t("profile.add")}
              </Button>
            </div>

            <div className="space-y-3">
              {addresses.map((addr) => (
                <div key={addr.id} className="flex items-center justify-between rounded-lg border border-border p-4">
                  <div className="flex items-center gap-3">
                    <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-muted">
                      <MapPin className="h-5 w-5 text-muted-foreground" />
                    </div>
                    <div>
                      <p className="text-sm font-medium text-foreground">{addr.street}</p>
                      <p className="text-xs text-muted-foreground">{formatAddressLine(addr)}</p>
                    </div>
                  </div>
                  <div className="flex items-center gap-2">
                    {addr.defaultAddress && (
                      <span className="rounded-full bg-accent/10 px-2.5 py-0.5 text-xs font-medium text-accent">
                        {t("newOrder.default")}
                      </span>
                    )}
                    {!addr.defaultAddress && (
                      <Button variant="ghost" size="sm" className="h-8 text-xs" onClick={() => defaultMut.mutate(addr.id)}>
                        {t("profile.setDefault")}
                      </Button>
                    )}
                    <Button
                      variant="ghost"
                      size="icon"
                      className="h-8 w-8 text-destructive hover:text-destructive"
                      onClick={() => deleteMut.mutate(addr.id)}
                      disabled={deleteMut.isPending}
                    >
                      <Trash2 className="h-3 w-3" />
                    </Button>
                  </div>
                </div>
              ))}
            </div>

            {showNewAddress && (
              <div className="mt-4 space-y-3 rounded-lg border border-border p-4">
                <div className="space-y-2">
                  <Label>{t("newOrder.street")}</Label>
                  <Input
                    placeholder={t("newOrder.streetPlaceholder")}
                    value={newAddr.street}
                    onChange={(e) => setNewAddr((p) => ({ ...p, street: e.target.value }))}
                  />
                </div>
                <div className="grid grid-cols-2 gap-3">
                  <div className="space-y-2">
                    <Label>{t("newOrder.city")}</Label>
                    <Input
                      placeholder={t("newOrder.cityPlaceholder")}
                      value={newAddr.city}
                      onChange={(e) => setNewAddr((p) => ({ ...p, city: e.target.value }))}
                    />
                  </div>
                  <div className="space-y-2">
                    <Label>{t("newOrder.zipCode")}</Label>
                    <Input
                      placeholder={t("newOrder.zipCodePlaceholder")}
                      value={newAddr.postalCode}
                      onChange={(e) => setNewAddr((p) => ({ ...p, postalCode: e.target.value }))}
                    />
                  </div>
                </div>
                <div className="space-y-2">
                  <Label>{t("profile.country")}</Label>
                  <Input value={newAddr.country} onChange={(e) => setNewAddr((p) => ({ ...p, country: e.target.value }))} />
                </div>
                {createAddrMut.isError && (
                  <p className="text-sm text-destructive">{(createAddrMut.error as ApiError).message}</p>
                )}
                <Button
                  type="button"
                  className="gap-2 gradient-hero border-0 text-primary-foreground hover:opacity-90"
                  disabled={createAddrMut.isPending}
                  onClick={() => createAddrMut.mutate()}
                >
                  <Check className="h-4 w-4" /> {t("profile.saveAddress")}
                </Button>
              </div>
            )}
          </div>
        )}

        {!staffUser && user ? (
          <div className="rounded-xl border border-border bg-card p-6 shadow-card">
            <h3 className="mb-2 flex items-center gap-2 font-display text-base font-semibold text-foreground">
              <Download className="h-4 w-4 shrink-0" aria-hidden />
              {t("profile.exportDataSectionTitle", { defaultValue: "Mes données personnelles (RGPD)" })}
            </h3>
            <p className="mb-4 text-sm text-muted-foreground">
              {t("profile.exportDataSectionHint", {
                defaultValue:
                  "Téléchargez une copie de toutes les données que nous détenons sur vous (profil, adresses, commandes, rendez-vous, factures).",
              })}
            </p>
            <Button
              type="button"
              variant="outline"
              className="w-full sm:w-auto"
              disabled={exportDataMut.isPending}
              onClick={() => exportDataMut.mutate()}
            >
              <Download className="mr-2 h-4 w-4" aria-hidden />
              {exportDataMut.isPending
                ? "…"
                : t("profile.exportDataButton", { defaultValue: "Télécharger mes données" })}
            </Button>
          </div>
        ) : null}

        {!staffUser && user ? (
          <div className="rounded-xl border border-destructive/25 bg-card p-6 shadow-card">
            <h3 className="mb-2 flex items-center gap-2 font-display text-base font-semibold text-destructive">
              <UserX className="h-4 w-4 shrink-0" aria-hidden />
              {t("profile.deleteAccountSectionTitle")}
            </h3>
            <p className="mb-4 text-sm text-muted-foreground">{t("profile.deleteAccountSectionHint")}</p>
            <Button
              type="button"
              variant="destructive"
              className="w-full sm:w-auto"
              onClick={() => {
                setDeleteConfirmPhrase("");
                setDeleteAccountOpen(true);
              }}
            >
              {t("profile.deleteAccountButton")}
            </Button>
          </div>
        ) : null}

        <Dialog
          open={deleteAccountOpen}
          onOpenChange={(open) => {
            setDeleteAccountOpen(open);
            if (!open) setDeleteConfirmPhrase("");
          }}
        >
          <DialogContent className="sm:max-w-md">
            <DialogHeader>
              <DialogTitle>{t("profile.deleteAccountModalTitle")}</DialogTitle>
              <DialogDescription className="text-left text-sm leading-relaxed text-muted-foreground">
                Conformément au RGPD, votre profil public sera désactivé. Cependant, la loi nous oblige à conserver vos
                données de facturation dans nos archives sécurisées pendant la durée légale de 7 ans avant suppression
                définitive.
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-2 py-2">
              <label htmlFor="delete-confirm-input" className="text-sm font-medium text-foreground">
                {t("profile.deleteAccountTypeLabel")}
              </label>
              <Input
                id="delete-confirm-input"
                autoComplete="off"
                placeholder="SUPPRIMER"
                value={deleteConfirmPhrase}
                onChange={(e) => setDeleteConfirmPhrase(e.target.value)}
              />
            </div>
            <DialogFooter className="gap-2 sm:gap-0">
              <Button type="button" variant="outline" onClick={() => setDeleteAccountOpen(false)}>
                {t("profile.cancel")}
              </Button>
              <Button
                type="button"
                variant="destructive"
                disabled={!canConfirmDelete || deleteAccountMut.isPending}
                onClick={() => deleteAccountMut.mutate()}
              >
                {deleteAccountMut.isPending ? "…" : t("profile.deleteAccountConfirm")}
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
      </div>
    </Layout>
  );
};

export default ProfilePage;
