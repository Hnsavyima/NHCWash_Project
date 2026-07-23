import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Eye, EyeOff } from "lucide-react";
import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { DataFetchState } from "@/components/backoffice/DataFetchState";
import { StarRating } from "@/components/reviews/StarRating";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Textarea } from "@/components/ui/textarea";
import { Label } from "@/components/ui/label";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { RadioGroup, RadioGroupItem } from "@/components/ui/radio-group";
import { toast } from "@/components/ui/sonner";
import { ApiError } from "@/lib/api";
import { getAdminReviews, hideReview, unhideReview } from "@/services/adminReviews";
import type { ReviewAdminDto } from "@/types";

const FILTERS = [
  { key: "reviews.filterAll", value: "" },
  { key: "reviews.statusPublished", value: "PUBLISHED" },
  { key: "reviews.statusHidden", value: "HIDDEN" },
] as const;

/** Predefined moderation reasons; label text comes from i18n (`reviews.hideReasons.*`). "other" needs a note. */
const HIDE_REASON_KEYS = ["inappropriate", "hateful", "personalData", "spam", "offTopic", "other"] as const;
type HideReasonKey = (typeof HIDE_REASON_KEYS)[number];
const NOTE_MAX = 400;

export default function ReviewsModeration() {
  const { t, i18n } = useTranslation();
  const locale = (i18n.language || "fr").slice(0, 2);
  const queryClient = useQueryClient();
  const [status, setStatus] = useState("");
  const [hideTarget, setHideTarget] = useState<ReviewAdminDto | null>(null);
  const [reasonKey, setReasonKey] = useState<HideReasonKey | "">("");
  const [reasonNote, setReasonNote] = useState("");

  const { data: reviews = [], isPending, isError, error } = useQuery({
    queryKey: ["adminReviews", status],
    queryFn: () => getAdminReviews(status || undefined),
  });

  const errorMsg = isError ? (error instanceof ApiError ? error.message : t("reviews.loadError")) : null;

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ["adminReviews"] });
    void queryClient.invalidateQueries({ queryKey: ["publicReviews"] });
  };

  const hideMutation = useMutation({
    mutationFn: ({ id, reason }: { id: number; reason?: string }) => hideReview(id, reason),
    onSuccess: () => {
      refresh();
      closeHideDialog();
      toast.success(t("reviews.hidden"));
    },
    onError: (e) => toast.error(e instanceof ApiError ? e.message : t("reviews.saveError")),
  });

  const closeHideDialog = () => {
    setHideTarget(null);
    setReasonKey("");
    setReasonNote("");
  };

  /** Stored reason = selected label (+ " — note" if provided); for "other" the note IS the reason. */
  const composeReason = (): string | undefined => {
    if (!reasonKey) return undefined;
    const note = reasonNote.trim();
    if (reasonKey === "other") return note || undefined;
    const label = t(`reviews.hideReasons.${reasonKey}`);
    return note ? `${label} — ${note}` : label;
  };

  const confirmHide = () => {
    if (!hideTarget) return;
    if (reasonKey === "other" && !reasonNote.trim()) {
      toast.error(t("reviews.otherReasonRequired"));
      return;
    }
    hideMutation.mutate({ id: hideTarget.id, reason: composeReason() });
  };

  const unhideMutation = useMutation({
    mutationFn: (id: number) => unhideReview(id),
    onSuccess: () => {
      refresh();
      toast.success(t("reviews.unhidden"));
    },
    onError: (e) => toast.error(e instanceof ApiError ? e.message : t("reviews.saveError")),
  });

  const formatDate = (iso: string | null) => (iso ? new Date(iso).toLocaleDateString(locale) : "—");

  return (
    <BackOfficeLayout>
      <div className="space-y-6">
        <div>
          <h1 className="font-display text-2xl font-bold text-foreground">{t("reviews.adminTitle")}</h1>
          <p className="text-sm text-muted-foreground">{t("reviews.adminSubtitle")}</p>
        </div>

        <div className="flex flex-wrap gap-2">
          {FILTERS.map((f) => (
            <button
              key={f.value || "ALL"}
              type="button"
              onClick={() => setStatus(f.value)}
              className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors ${
                status === f.value ? "bg-primary/10 text-primary" : "text-muted-foreground hover:bg-muted"
              }`}
            >
              {t(f.key)}
            </button>
          ))}
        </div>

        <DataFetchState loading={isPending} error={errorMsg} empty={!isPending && !errorMsg && reviews.length === 0}>
          <div className="overflow-hidden rounded-xl border border-border bg-card shadow-card">
            <div className="overflow-x-auto">
              <table className="w-full min-w-[820px] text-left text-sm">
                <thead>
                  <tr className="border-b border-border bg-muted/40 text-xs font-medium uppercase tracking-wider text-muted-foreground">
                    <th className="px-6 py-3">{t("reviews.colAuthor")}</th>
                    <th className="px-6 py-3">{t("reviews.colRating")}</th>
                    <th className="px-6 py-3">{t("reviews.colComment")}</th>
                    <th className="px-6 py-3">{t("reviews.colStatus")}</th>
                    <th className="px-6 py-3">{t("reviews.colDate")}</th>
                    <th className="px-6 py-3 text-right">{t("reviews.colActions")}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {reviews.map((r) => (
                    <tr key={r.id} className="align-top transition-colors hover:bg-muted/30">
                      <td className="px-6 py-4">
                        <div className="font-medium text-foreground">{r.authorName || "—"}</div>
                        <div className="text-xs text-muted-foreground">{r.authorEmail}</div>
                      </td>
                      <td className="px-6 py-4"><StarRating value={r.rating} size={16} /></td>
                      <td className="max-w-xs px-6 py-4 text-muted-foreground">
                        {r.comment ? (r.comment.length > 120 ? `${r.comment.slice(0, 120)}…` : r.comment) : "—"}
                        {r.hiddenReason ? (
                          <div className="mt-1 text-xs italic text-destructive">
                            {t("reviews.hiddenReasonLabel")}: {r.hiddenReason}
                          </div>
                        ) : null}
                      </td>
                      <td className="px-6 py-4">
                        {r.status === "HIDDEN" ? (
                          <Badge variant="secondary">{t("reviews.statusHidden")}</Badge>
                        ) : (
                          <Badge className="bg-success/15 text-success hover:bg-success/20">
                            {t("reviews.statusPublished")}
                          </Badge>
                        )}
                      </td>
                      <td className="whitespace-nowrap px-6 py-4 text-muted-foreground">{formatDate(r.createdAt)}</td>
                      <td className="px-6 py-4 text-right">
                        {r.status === "HIDDEN" ? (
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            className="gap-1.5"
                            disabled={unhideMutation.isPending}
                            onClick={() => unhideMutation.mutate(r.id)}
                          >
                            <Eye className="h-4 w-4" /> {t("reviews.unhide")}
                          </Button>
                        ) : (
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            className="gap-1.5 text-destructive hover:text-destructive"
                            onClick={() => {
                              setHideTarget(r);
                              setReasonKey("");
                              setReasonNote("");
                            }}
                          >
                            <EyeOff className="h-4 w-4" /> {t("reviews.hide")}
                          </Button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </DataFetchState>
      </div>

      <Dialog open={hideTarget != null} onOpenChange={(open) => !open && closeHideDialog()}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{t("reviews.hideDialogTitle")}</DialogTitle>
            <DialogDescription>{t("reviews.hideDialogDesc")}</DialogDescription>
          </DialogHeader>
          <div className="space-y-4 py-2">
            <div className="space-y-2">
              <Label>{t("reviews.hideReasonLabel")}</Label>
              <RadioGroup
                value={reasonKey}
                onValueChange={(v) => setReasonKey(v as HideReasonKey)}
                className="gap-2"
              >
                {HIDE_REASON_KEYS.map((key) => (
                  <label
                    key={key}
                    htmlFor={`hide-reason-${key}`}
                    className="flex cursor-pointer items-center gap-2 rounded-md border border-border px-3 py-2 text-sm hover:bg-muted/50 has-[:checked]:border-primary has-[:checked]:bg-primary/5"
                  >
                    <RadioGroupItem id={`hide-reason-${key}`} value={key} />
                    <span>{t(`reviews.hideReasons.${key}`)}</span>
                  </label>
                ))}
              </RadioGroup>
            </div>
            <div className="space-y-2">
              <Label htmlFor="hide-note">
                {reasonKey === "other" ? t("reviews.otherNoteRequired") : t("reviews.hideNoteOptional")}
              </Label>
              <Textarea
                id="hide-note"
                value={reasonNote}
                maxLength={NOTE_MAX}
                rows={3}
                placeholder={reasonKey === "other" ? t("reviews.otherNotePlaceholder") : undefined}
                onChange={(e) => setReasonNote(e.target.value)}
              />
            </div>
          </div>
          <DialogFooter className="gap-2 sm:gap-0">
            <Button type="button" variant="outline" onClick={closeHideDialog}>
              {t("reviews.cancel")}
            </Button>
            <Button type="button" disabled={hideMutation.isPending} onClick={confirmHide}>
              {t("reviews.confirmHide")}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </BackOfficeLayout>
  );
}
