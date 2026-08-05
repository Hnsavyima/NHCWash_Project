import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { useQuery } from "@tanstack/react-query";
import { BadgeCheck, Languages, MessageSquare, PenLine } from "lucide-react";
import { getPublicReviews, translateReview } from "@/services/reviews";
import { StarRating } from "@/components/reviews/StarRating";
import { Button } from "@/components/ui/button";
import { ApiError } from "@/lib/api";
import { dateLocaleFromI18n } from "@/lib/dateLocaleFromI18n";

/** What we know about one card's translation once the visitor has asked for it. */
type CardTranslation = {
  text: string;
  /** Language DeepL detected on the original, lowercased ("fr"); null when it reported none. */
  detected: string | null;
  /** False while the visitor is looking at the original again. */
  showing: boolean;
};

/** Public review wall on the landing page: average + count, then cards with a "show more" control. */
export function ReviewsSection() {
  const { t, i18n } = useTranslation();
  const lang = (i18n.language || "fr").slice(0, 2).toLowerCase();
  const locale = dateLocaleFromI18n(lang);
  const [size, setSize] = useState(6);

  // Per-card translation state, keyed by review id. Deliberately local and non-persistent: the server
  // already caches translations, so a reload costing one cheap cache hit is preferable to holding
  // review text in client storage.
  const [translations, setTranslations] = useState<Record<number, CardTranslation>>({});
  const [pendingId, setPendingId] = useState<number | null>(null);
  const [errors, setErrors] = useState<Record<number, string>>({});

  // A language switch invalidates every translation on screen: they were produced for the previous
  // interface language.
  useEffect(() => {
    setTranslations({});
    setErrors({});
  }, [lang]);

  const onTranslate = async (id: number) => {
    const existing = translations[id];
    if (existing) {
      // Already fetched — this is just the original/translation toggle, no network call.
      setTranslations((prev) => ({ ...prev, [id]: { ...existing, showing: !existing.showing } }));
      return;
    }
    setPendingId(id);
    setErrors((prev) => {
      const next = { ...prev };
      delete next[id];
      return next;
    });
    try {
      const dto = await translateReview(id, lang);
      setTranslations((prev) => ({
        ...prev,
        [id]: {
          text: dto.translatedText,
          detected: dto.detectedSourceLang ? dto.detectedSourceLang.slice(0, 2).toLowerCase() : null,
          showing: true,
        },
      }));
    } catch (err) {
      // The backend answers 503 with a human sentence when DeepL is unreachable, out of quota or
      // unconfigured; surface that rather than a generic failure. Inline, not a toast: the failure
      // belongs to one card, not to the page.
      const message = err instanceof ApiError && err.message ? err.message : t("reviews.translateError");
      setErrors((prev) => ({ ...prev, [id]: message }));
    } finally {
      setPendingId(null);
    }
  };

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
              {reviews.map((r) => {
                const tr = translations[r.id];
                const showingTranslation = !!tr?.showing;
                // Once DeepL has told us the original language, stop offering to translate a review
                // that is already in the interface language.
                const sameLanguage = !!tr && tr.detected === lang;
                return (
                <div key={r.id} className="flex flex-col rounded-xl border border-border bg-card p-6 shadow-card">
                  <div className="flex items-center justify-between">
                    <StarRating value={r.rating} />
                    <span className="inline-flex items-center gap-1 rounded-full bg-success/10 px-2 py-0.5 text-xs font-medium text-success">
                      <BadgeCheck className="h-3.5 w-3.5" /> {t("reviews.verified")}
                    </span>
                  </div>
                  {r.comment && (
                    <p className="mt-3 flex-1 text-sm leading-relaxed text-foreground">
                      {showingTranslation ? tr.text : r.comment}
                    </p>
                  )}
                  {r.comment && (
                    <div className="mt-3">
                      {showingTranslation && (
                        <p className="mb-1 text-xs italic text-muted-foreground">
                          {t("reviews.machineTranslated")}
                        </p>
                      )}
                      {sameLanguage && !showingTranslation ? (
                        <p className="text-xs text-muted-foreground">{t("reviews.alreadyInLanguage")}</p>
                      ) : (
                        <button
                          type="button"
                          onClick={() => onTranslate(r.id)}
                          disabled={pendingId === r.id}
                          className="inline-flex items-center gap-1 text-xs font-medium text-primary underline-offset-2 hover:underline disabled:opacity-60"
                        >
                          <Languages className="h-3.5 w-3.5" />
                          {pendingId === r.id
                            ? t("reviews.translating")
                            : showingTranslation
                              ? t("reviews.showOriginal")
                              : tr
                                ? t("reviews.showTranslation")
                                : t("reviews.translate")}
                        </button>
                      )}
                      {errors[r.id] && (
                        <p className="mt-1 text-xs text-destructive" role="status">
                          {errors[r.id]}
                        </p>
                      )}
                    </div>
                  )}
                  <div className="mt-4 flex items-center justify-between border-t border-border pt-3 text-xs text-muted-foreground">
                    <span className="font-medium text-foreground">{r.displayName}</span>
                    <span>
                      {formatDate(r.createdAt)}
                      {r.edited ? ` · ${t("reviews.edited")}` : ""}
                    </span>
                  </div>
                </div>
                );
              })}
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
