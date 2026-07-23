import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Droplets, Info, ShieldAlert, Trash2 } from "lucide-react";
import { StarRating } from "@/components/reviews/StarRating";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { Label } from "@/components/ui/label";
import { toast } from "@/components/ui/sonner";
import LanguageSwitcher from "@/components/LanguageSwitcher";
import { CompanyBrandName } from "@/components/CompanyBrandName";
import { useAuth } from "@/auth/AuthContext";
import { isStaff } from "@/auth/roles";
import { ApiError } from "@/lib/api";
import { createReview, deleteReview, getMyReview, updateReview } from "@/services/reviews";
import type { MyReviewDto } from "@/types";

const MAX_COMMENT = 1000;

/**
 * Standalone "leave a review" page reached from the public landing (route `/review`, any authenticated user).
 * Staff accounts get a dedicated "reviews are for clients" message; clients see the create/edit/delete form
 * or a friendly eligibility notice. On success the visitor returns to the landing reviews wall.
 */
export default function ReviewPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { user, logout } = useAuth();
  const staff = isStaff(user?.roles);

  const { data, isLoading } = useQuery({
    queryKey: ["myReview"],
    queryFn: getMyReview,
    enabled: !staff,
  });
  const review = data?.review ?? null;
  const canReview = data?.canReview ?? false;

  const [rating, setRating] = useState(0);
  const [comment, setComment] = useState("");

  useEffect(() => {
    if (review) {
      setRating(review.rating);
      setComment(review.comment ?? "");
    }
  }, [review]);

  const invalidatePublic = () => queryClient.invalidateQueries({ queryKey: ["publicReviews"] });
  const backToWall = () => navigate("/#reviews");

  // Staff cannot post reviews: returning to the landing fully logs them out (reuse the shared logout)
  // and drops any cached authenticated data, so the landing renders in a clean logged-out state.
  const logoutAndHome = () => {
    logout();
    queryClient.clear();
    navigate("/");
  };

  const saveMutation = useMutation({
    mutationFn: () => {
      const body = { rating, comment: comment.trim() || null };
      return review ? updateReview(body) : createReview(body);
    },
    onSuccess: (res: MyReviewDto) => {
      queryClient.setQueryData(["myReview"], res);
      void invalidatePublic();
      toast.success(t("reviews.saved"));
      backToWall();
    },
    onError: (e) => toast.error(e instanceof ApiError ? e.message : t("reviews.saveError")),
  });

  const deleteMutation = useMutation({
    mutationFn: deleteReview,
    onSuccess: () => {
      setRating(0);
      setComment("");
      void queryClient.invalidateQueries({ queryKey: ["myReview"] });
      void invalidatePublic();
      toast.success(t("reviews.deleted"));
      backToWall();
    },
    onError: (e) => toast.error(e instanceof ApiError ? e.message : t("reviews.saveError")),
  });

  const submit = () => {
    if (rating < 1) {
      toast.error(t("reviews.ratingRequired"));
      return;
    }
    saveMutation.mutate();
  };

  const notEligible = !staff && !isLoading && !review && !canReview;

  return (
    <div className="flex min-h-screen flex-col bg-background">
      <header className="flex items-center justify-between border-b border-border bg-card px-4 py-4 sm:px-8">
        <Link to="/" className="flex items-center gap-2">
          <div className="flex h-9 w-9 items-center justify-center rounded-lg gradient-hero">
            <Droplets className="h-5 w-5 text-primary-foreground" />
          </div>
          <CompanyBrandName className="font-display text-xl font-bold text-foreground" />
        </Link>
        <LanguageSwitcher />
      </header>

      <main className="flex flex-1 justify-center px-4 py-10">
        <div className="w-full max-w-2xl space-y-6">
          <div>
            <h1 className="font-display text-2xl font-bold text-foreground">{t("reviews.myReviewTitle")}</h1>
            <p className="text-sm text-muted-foreground">{t("reviews.myReviewSubtitle")}</p>
          </div>

          {staff ? (
            <div className="space-y-4 rounded-xl border border-border bg-muted/40 p-5">
              <div className="flex items-start gap-3">
                <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-primary" aria-hidden />
                <p className="text-sm text-muted-foreground">{t("reviews.clientOnly")}</p>
              </div>
              <Button type="button" variant="outline" onClick={logoutAndHome}>
                {t("reviews.logoutAndHome")}
              </Button>
            </div>
          ) : isLoading ? (
            <p className="text-sm text-muted-foreground">…</p>
          ) : notEligible ? (
            <div className="flex items-start gap-3 rounded-xl border border-border bg-muted/40 p-5">
              <Info className="mt-0.5 h-5 w-5 shrink-0 text-primary" aria-hidden />
              <p className="text-sm text-muted-foreground">{t("reviews.notEligible")}</p>
            </div>
          ) : (
            <div className="space-y-5 rounded-xl border border-border bg-card p-6 shadow-card">
              {review && (
                <p className="rounded-md border border-primary/20 bg-primary/5 px-3 py-2 text-xs text-muted-foreground">
                  {t("reviews.alreadyPostedHint")}
                  {review.edited ? ` · ${t("reviews.edited")}` : ""}
                </p>
              )}
              <div className="space-y-2">
                <Label>{t("reviews.yourRating")}</Label>
                <StarRating value={rating} onChange={setRating} size={28} label={t("reviews.yourRating")} />
              </div>
              <div className="space-y-2">
                <Label htmlFor="review-comment">{t("reviews.yourComment")}</Label>
                <Textarea
                  id="review-comment"
                  value={comment}
                  maxLength={MAX_COMMENT}
                  onChange={(e) => setComment(e.target.value)}
                  rows={4}
                  placeholder={t("reviews.commentPlaceholder")}
                />
                <p className="text-right text-xs text-muted-foreground">{comment.length}/{MAX_COMMENT}</p>
              </div>
              <div className="flex flex-wrap items-center justify-between gap-3">
                <Button type="button" onClick={submit} disabled={saveMutation.isPending}>
                  {review ? t("reviews.update") : t("reviews.publish")}
                </Button>
                {review && (
                  <Button
                    type="button"
                    variant="outline"
                    className="gap-2 text-destructive hover:text-destructive"
                    disabled={deleteMutation.isPending}
                    onClick={() => deleteMutation.mutate()}
                  >
                    <Trash2 className="h-4 w-4" /> {t("reviews.delete")}
                  </Button>
                )}
              </div>
            </div>
          )}

          {!staff && (
            <div>
              <Link to="/" className="text-sm text-primary hover:underline">
                {t("reviews.backToHome")}
              </Link>
            </div>
          )}
        </div>
      </main>
    </div>
  );
}
