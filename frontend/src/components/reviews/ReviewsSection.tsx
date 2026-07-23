import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { useQuery } from "@tanstack/react-query";
import { BadgeCheck, MessageSquare, PenLine } from "lucide-react";
import { getPublicReviews } from "@/services/reviews";
import { StarRating } from "@/components/reviews/StarRating";
import { Button } from "@/components/ui/button";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";

/** Public review wall on the landing page: average + count, then cards with a "show more" control. */
export function ReviewsSection() {
  const { t, i18n } = useTranslation();
  const locale = dateLocaleFromI18n((i18n.language || "fr").slice(0, 2));
  const [size, setSize] = useState(6);

  // When arriving from the review form (navigate("/#reviews")), bring the wall into view.
  useEffect(() => {
    if (window.location.hash === "#reviews") {
      document.getElementById("reviews")?.scrollIntoView({ behavior: "smooth" });
    }
  }, []);

  const { data, isLoading } = useQuery({
    queryKey: ["publicReviews", size],
    queryFn: () => getPublicReviews(0, size),
  });

  const reviews = data?.content ?? [];
  const summary = data?.summary;
  const total = data?.totalElements ?? 0;

  const formatDate = (iso: string | null) =>
    iso ? new Date(iso).toLocaleDateString(locale, { day: "numeric", month: "long", year: "numeric" }) : "";

  return (
    <section id="reviews" className="py-20">
      <div className="container mx-auto px-4">
        <div className="mb-10 text-center">
          <h2 className="font-display text-3xl font-bold text-foreground">{t("reviews.wallTitle")}</h2>
          <p className="mt-3 text-muted-foreground">{t("reviews.wallSubtitle")}</p>
          {summary && summary.count > 0 && (
            <div className="mt-5 inline-flex items-center gap-3 rounded-full border border-border bg-card px-5 py-2 shadow-sm">
              <StarRating value={Math.round(summary.average)} />
              <span className="font-display text-lg font-bold text-foreground">
                {summary.average.toFixed(1)}<span className="text-sm font-normal text-muted-foreground">/5</span>
              </span>
              <span className="text-sm text-muted-foreground">
                {t("reviews.countLabel", { count: summary.count })}
              </span>
            </div>
          )}
          <div className="mt-6">
            <Button asChild className="gap-2">
              <Link to="/review">
                <PenLine className="h-4 w-4" /> {t("reviews.leaveReview")}
              </Link>
            </Button>
          </div>
        </div>

        {!isLoading && reviews.length === 0 ? (
          <div className="mx-auto flex max-w-md flex-col items-center rounded-xl border border-border bg-card p-10 text-center">
            <MessageSquare className="h-10 w-10 text-muted-foreground/50" />
            <p className="mt-4 text-sm text-muted-foreground">{t("reviews.emptyPublic")}</p>
          </div>
        ) : (
          <>
            <div className="grid gap-6 md:grid-cols-2 lg:grid-cols-3">
              {reviews.map((r) => (
                <div key={r.id} className="flex flex-col rounded-xl border border-border bg-card p-6 shadow-card">
                  <div className="flex items-center justify-between">
                    <StarRating value={r.rating} />
                    <span className="inline-flex items-center gap-1 rounded-full bg-success/10 px-2 py-0.5 text-xs font-medium text-success">
                      <BadgeCheck className="h-3.5 w-3.5" /> {t("reviews.verified")}
                    </span>
                  </div>
                  {r.comment && <p className="mt-3 flex-1 text-sm leading-relaxed text-foreground">{r.comment}</p>}
                  <div className="mt-4 flex items-center justify-between border-t border-border pt-3 text-xs text-muted-foreground">
                    <span className="font-medium text-foreground">{r.displayName}</span>
                    <span>
                      {formatDate(r.createdAt)}
                      {r.edited ? ` · ${t("reviews.edited")}` : ""}
                    </span>
                  </div>
                </div>
              ))}
            </div>
            {reviews.length < total && size < 50 && (
              <div className="mt-8 text-center">
                <Button type="button" variant="outline" onClick={() => setSize((s) => Math.min(50, s + 6))}>
                  {t("reviews.showMore")}
                </Button>
              </div>
            )}
          </>
        )}
      </div>
    </section>
  );
}
