import { useState } from "react";
import { Link } from "react-router-dom";
import { Loader2, Mail, MapPin, Phone, Clock } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { useTranslation } from "react-i18next";
import { PageSeo } from "@/components/seo/PageSeo";
import { PublicNavbar } from "@/components/PublicNavbar";
import { Footer } from "@/components/Footer";
import { usePublicGlobalSettings } from "@/hooks/usePublicGlobalSettings";
import { submitContactForm } from "@/services/contact";
import { ApiError } from "@/lib/api";
import { openingHoursDisplayText } from "@/lib/openingHours";
import { toast } from "@/components/ui/sonner";

const initial = { name: "", email: "", phone: "", subject: "", message: "" };

/** Bloc d'informations de contact alimenté par les paramètres publics du site.
 * Chaque ligne dont la valeur est absente est masquée (jamais de libellé vide). */
function ContactInfoCard() {
  const { t, i18n } = useTranslation();
  const { data: site } = usePublicGlobalSettings();

  const name = site?.companyName?.trim();
  const address = site?.address?.trim();
  const email = site?.contactEmail?.trim();
  const phone = site?.contactPhone?.trim();
  // Jamais la valeur brute : la colonne peut contenir un document JSON (voir lib/openingHours).
  const hours = openingHoursDisplayText(
    site?.openingHoursDescription,
    i18n.language,
    t("landing.openingHoursClosed"),
  );
  const telHref = phone ? `tel:${phone.replace(/[^+\d]/g, "")}` : null;

  // Nothing to show → render nothing (the form then takes the full width gracefully).
  if (!name && !address && !email && !phone && !hours) return null;

  return (
    <aside className="rounded-xl border border-border bg-card p-6 shadow-card">
      {name ? (
        <h2 className="font-display text-lg font-semibold text-foreground">{name}</h2>
      ) : null}
      <ul className="mt-4 space-y-4 text-sm text-muted-foreground">
        {address ? (
          <li className="flex items-start gap-3">
            <MapPin className="mt-0.5 h-5 w-5 shrink-0 text-primary" aria-hidden />
            <span className="whitespace-pre-line">{address}</span>
          </li>
        ) : null}
        {email ? (
          <li className="flex items-start gap-3">
            <Mail className="mt-0.5 h-5 w-5 shrink-0 text-primary" aria-hidden />
            <a href={`mailto:${email}`} className="transition-colors hover:text-primary hover:underline">
              {email}
            </a>
          </li>
        ) : null}
        {phone && telHref ? (
          <li className="flex items-start gap-3">
            <Phone className="mt-0.5 h-5 w-5 shrink-0 text-primary" aria-hidden />
            <a href={telHref} className="transition-colors hover:text-primary hover:underline">
              {phone}
            </a>
          </li>
        ) : null}
        {hours ? (
          <li className="flex items-start gap-3">
            <Clock className="mt-0.5 h-5 w-5 shrink-0 text-primary" aria-hidden />
            <div>
              <p className="font-medium text-foreground">{t("landing.openingHours")}</p>
              <p className="mt-1 whitespace-pre-line">{hours}</p>
            </div>
          </li>
        ) : null}
      </ul>
    </aside>
  );
}

export default function ContactPage() {
  const { t } = useTranslation();
  const [form, setForm] = useState(initial);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    // Mirror the backend rule: at least one of email/phone is required.
    if (!form.email.trim() && !form.phone.trim()) {
      toast.error(t("contactPage.emailOrPhoneRequired"), { position: "bottom-right" });
      return;
    }
    setIsSubmitting(true);
    try {
      await submitContactForm(form);
      toast.success(t("contact.successMessage"), { position: "bottom-right" });
      setForm(initial);
    } catch (err) {
      const msg =
        err instanceof ApiError && err.status === 429
          ? t("contactPage.rateLimited")
          : t("contact.errorMessage");
      toast.error(msg, { position: "bottom-right" });
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen flex-col bg-background">
      <PageSeo titleKey="seo.contact.title" descriptionKey="seo.contact.description" />
      <PublicNavbar />

      <main className="container mx-auto max-w-5xl flex-1 px-4 py-10 md:py-14">
        <h1 className="font-display text-2xl font-bold tracking-tight text-foreground md:text-3xl">
          {t("contactPage.title")}
        </h1>
        <p className="mt-2 text-sm text-muted-foreground md:text-base">{t("contactPage.subtitle")}</p>
        <p className="mt-1 text-xs text-muted-foreground">{t("contactPage.requiredHint")}</p>

        <div className="mt-8 grid gap-8 lg:grid-cols-2 lg:items-start">
          <ContactInfoCard />

          <form onSubmit={(e) => void handleSubmit(e)} className="space-y-5">
            <div className="space-y-2">
              <Label htmlFor="contact-name">{t("contactPage.name")}</Label>
              <Input
                id="contact-name"
                name="name"
                autoComplete="name"
                required
                maxLength={200}
                value={form.name}
                onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))}
                className="bg-card"
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="contact-email">{t("contactPage.email")}</Label>
              <Input
                id="contact-email"
                name="email"
                type="email"
                autoComplete="email"
                maxLength={254}
                value={form.email}
                onChange={(e) => setForm((f) => ({ ...f, email: e.target.value }))}
                className="bg-card"
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="contact-phone">{t("contactPage.phone")}</Label>
              <Input
                id="contact-phone"
                name="phone"
                type="tel"
                autoComplete="tel"
                maxLength={40}
                value={form.phone}
                onChange={(e) => setForm((f) => ({ ...f, phone: e.target.value }))}
                className="bg-card"
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="contact-subject">{t("contactPage.subject")}</Label>
              <Input
                id="contact-subject"
                name="subject"
                required
                maxLength={200}
                value={form.subject}
                onChange={(e) => setForm((f) => ({ ...f, subject: e.target.value }))}
                className="bg-card"
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="contact-message">{t("contactPage.message")}</Label>
              <Textarea
                id="contact-message"
                name="message"
                required
                rows={5}
                maxLength={8000}
                value={form.message}
                onChange={(e) => setForm((f) => ({ ...f, message: e.target.value }))}
                className="min-h-[140px] resize-y bg-card"
              />
            </div>
            <Button type="submit" className="w-full gap-2 gradient-hero border-0" size="lg" disabled={isSubmitting}>
              {isSubmitting ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" />
                  {t("contactPage.submitting")}
                </>
              ) : (
                t("contactPage.submit")
              )}
            </Button>
          </form>
        </div>

        <p className="mt-8 text-center text-sm text-muted-foreground">
          <Button variant="link" asChild className="h-auto p-0 text-muted-foreground">
            <Link to="/">{t("placeholder.backHome")}</Link>
          </Button>
        </p>
      </main>

      <Footer />
    </div>
  );
}
