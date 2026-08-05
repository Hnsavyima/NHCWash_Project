import { useEffect, useState } from "react";
import { User as UserIcon, Pencil } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useTranslation } from "react-i18next";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "@/components/ui/sonner";
import { getMe, patchUserMe } from "@/services/users";
import { useAuth } from "@/auth/AuthContext";
import { ApiError } from "@/lib/api";
import { isValidBelgianPhone } from "@/lib/phonePolicy";
import { applyPreferredLanguage } from "@/i18n/applyPreferredLanguage";
import {
  PROFILE_LANG_OPTIONS,
  parsePreferredToUi,
  profileLangToBackend,
  type UiLangCode,
} from "@/lib/profilePreferredLanguage";
import { cn } from "@/lib/utils";
import type { User } from "@/types";

type StandaloneProps = {
  variant?: "standalone";
  idPrefix?: string;
  headingVariant?: "profile" | "settings";
  className?: string;
};

type ControlledProps = {
  variant: "controlled";
  user: User | null | undefined;
  isLoadingUser: boolean;
  fetchError?: Error | null;
  idPrefix?: string;
  headingVariant?: "profile" | "settings";
  className?: string;
};

export type PersonalInfoFormProps = StandaloneProps | ControlledProps;

export function PersonalInfoForm(props: PersonalInfoFormProps) {
  const idPrefix = props.idPrefix ?? "personal";
  const headingVariant = props.headingVariant ?? "profile";
  const className = props.className;

  const { t, i18n } = useTranslation();
  const qc = useQueryClient();
  const { refreshUser } = useAuth();

  const internalQuery = useQuery({
    queryKey: ["me"],
    queryFn: getMe,
    enabled: props.variant !== "controlled",
  });

  const user = props.variant === "controlled" ? props.user : internalQuery.data;
  const isLoadingUser =
    props.variant === "controlled" ? props.isLoadingUser : internalQuery.isLoading;
  const fetchError =
    props.variant === "controlled" ? props.fetchError ?? null : internalQuery.error;

  const [editing, setEditing] = useState(false);
  const [firstName, setFirstName] = useState("");
  const [lastName, setLastName] = useState("");
  const [phone, setPhone] = useState("");
  const [profileLang, setProfileLang] = useState<UiLangCode>("fr");

  // Le numéro n'est contrôlé que s'il CHANGE — même règle d'antériorité que le serveur. Un client dont
  // le numéro enregistré est invalide (antérieur à la règle) doit pouvoir modifier son prénom sans voir
  // une erreur sur un champ auquel il n'a pas touché.
  const storedPhone = (user?.phone || "").trim();
  const phoneChanged = phone.trim() !== storedPhone;
  const phoneInvalid = editing && phoneChanged && phone.trim() !== "" && !isValidBelgianPhone(phone);

  const startEdit = () => {
    if (!user) return;
    setFirstName(user.firstName);
    setLastName(user.lastName);
    setPhone(user.phone || "");
    setProfileLang(parsePreferredToUi(user.preferredLanguage));
    setEditing(true);
  };

  useEffect(() => {
    if (!user || editing) return;
    setProfileLang(parsePreferredToUi(user.preferredLanguage));
  }, [user, editing]);

  const updateMut = useMutation({
    mutationFn: () =>
      patchUserMe({
        firstName: firstName.trim(),
        lastName: lastName.trim(),
        phone: phone.trim() || null,
        preferredLanguage: profileLangToBackend(profileLang),
      }),
    onSuccess: async (updated) => {
      const uiLang = parsePreferredToUi(updated.preferredLanguage);
      await i18n.changeLanguage(uiLang);
      await applyPreferredLanguage(i18n, updated.preferredLanguage);
      await qc.invalidateQueries({ queryKey: ["me"] });
      await refreshUser();
      setEditing(false);
      toast.success(t("toast.profileSaved"));
    },
    onError: (e) => {
      toast.error(e instanceof ApiError ? e.message : t("auth.errorGeneric"));
    },
  });

  const titleClass =
    headingVariant === "settings"
      ? "flex items-center gap-2 font-display text-lg font-semibold text-foreground"
      : "flex items-center gap-2 font-display text-base font-semibold text-foreground";
  const TitleTag = headingVariant === "settings" ? "h2" : "h3";

  const displayLanguageLabel = t(
    PROFILE_LANG_OPTIONS.find((o) => o.code === parsePreferredToUi(user?.preferredLanguage))?.labelKey ?? "profile.langFr"
  );

  return (
    <div className={cn("rounded-xl border border-border bg-card p-6 shadow-card", className)}>
      <div className="mb-4 flex items-center justify-between">
        <TitleTag className={titleClass}>
          <UserIcon className="h-4 w-4 text-primary" aria-hidden />
          {t("profile.personalInfo")}
        </TitleTag>
        {!user || isLoadingUser ? null : !editing ? (
          <Button variant="outline" size="sm" className="gap-1" onClick={startEdit}>
            <Pencil className="h-3 w-3" aria-hidden />
            {t("profile.edit")}
          </Button>
        ) : (
          <div className="flex gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={() => {
                if (user) {
                  setFirstName(user.firstName);
                  setLastName(user.lastName);
                  setPhone(user.phone || "");
                  setProfileLang(parsePreferredToUi(user.preferredLanguage));
                }
                setEditing(false);
              }}
            >
              {t("profile.cancel")}
            </Button>
            <Button
              size="sm"
              disabled={updateMut.isPending || phoneInvalid}
              onClick={() => updateMut.mutate()}
              className="gradient-hero border-0"
            >
              {updateMut.isPending ? "…" : t("profile.save")}
            </Button>
          </div>
        )}
      </div>

      {fetchError && !user ? (
        <p className="text-sm text-destructive">{(fetchError as Error).message}</p>
      ) : null}

      {isLoadingUser && !user ? (
        <p className="text-sm text-muted-foreground">…</p>
      ) : user ? (
        <div className="grid gap-4 sm:grid-cols-2">
          <div className="space-y-2">
            <Label htmlFor={`${idPrefix}-firstName`}>{t("auth.firstName")}</Label>
            <Input
              id={`${idPrefix}-firstName`}
              autoComplete="given-name"
              value={editing ? firstName : user.firstName}
              readOnly={!editing}
              onChange={(e) => setFirstName(e.target.value)}
            />
          </div>
          <div className="space-y-2">
            <Label htmlFor={`${idPrefix}-lastName`}>{t("auth.lastName")}</Label>
            <Input
              id={`${idPrefix}-lastName`}
              autoComplete="family-name"
              value={editing ? lastName : user.lastName}
              readOnly={!editing}
              onChange={(e) => setLastName(e.target.value)}
            />
          </div>
          <div className="space-y-2 sm:col-span-2">
            <Label htmlFor={`${idPrefix}-email`}>{t("auth.email")}</Label>
            <Input id={`${idPrefix}-email`} type="email" value={user.email} readOnly className="bg-muted/50" />
          </div>
          <div className="space-y-2 sm:col-span-2">
            <Label htmlFor={`${idPrefix}-phone`}>{t("auth.phone")}</Label>
            <Input
              id={`${idPrefix}-phone`}
              type="tel"
              autoComplete="tel"
              value={editing ? phone : user.phone || ""}
              readOnly={!editing}
              onChange={(e) => setPhone(e.target.value)}
              aria-invalid={phoneInvalid || undefined}
            />
            {phoneInvalid && <p className="text-xs text-destructive">{t("auth.phoneInvalid")}</p>}
          </div>
          <div className="space-y-2 sm:col-span-2">
            <Label htmlFor={`${idPrefix}-lang-select`}>{t("auth.preferredLanguage")}</Label>
            {editing ? (
              <select
                id={`${idPrefix}-lang-select`}
                value={profileLang}
                onChange={(e) => setProfileLang(e.target.value as UiLangCode)}
                className="flex h-10 w-full items-center justify-between rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus:outline-none focus:ring-2 focus:ring-ring focus:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-50 appearance-none"
                style={{
                  backgroundImage:
                    'url("data:image/svg+xml;charset=US-ASCII,%3Csvg%20xmlns%3D%22http%3A%2F%2Fwww.w3.org%2F2000%2Fsvg%22%20width%3D%2224%22%20height%3D%2224%22%20viewBox%3D%220%200%2024%2024%22%20fill%3D%22none%22%20stroke%3D%22currentColor%22%20stroke-width%3D%222%22%20stroke-linecap%3D%22round%22%20stroke-linejoin%3D%22round%22%3E%3Cpolyline%20points%3D%226%209%2012%2015%2018%209%22%3E%3C%2Fpolyline%3E%3C%2Fsvg%3E")',
                  backgroundRepeat: "no-repeat",
                  backgroundPosition: "right 0.75rem center",
                  backgroundSize: "1em",
                }}
              >
                {PROFILE_LANG_OPTIONS.map((option) => (
                  <option key={option.code} value={option.code}>
                    {t(option.labelKey)}
                  </option>
                ))}
              </select>
            ) : (
              <p className="flex h-10 w-full items-center rounded-md border border-input bg-muted/50 px-3 py-2 text-sm text-muted-foreground">
                {displayLanguageLabel || "Français"}
              </p>
            )}
          </div>
        </div>
      ) : null}

      {updateMut.isError && (
        <p className="mt-2 text-sm text-destructive">{(updateMut.error as ApiError).message}</p>
      )}
    </div>
  );
}
