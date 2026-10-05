# Known limitations

This document lists limitations that were identified during development and deliberately left
unresolved, with the reasoning behind each call and what closing the gap would require. It does not
list open bugs — those belong in issue tracking, not here — only trade-offs that were made
consciously and are still true of the current codebase.

## Single URL space for four languages

The site serves French, English, Dutch and German from a single route tree (`App.tsx`) — there is no
`/en/...`, `/nl/...`, `/de/...` prefix, no `hreflang` alternate tags, and the active language is a
client-side preference (`i18n.changeLanguage`), not part of the URL. A search engine or a shared link
therefore always resolves to one canonical URL per page regardless of language, and cannot index or
link directly to a specific-language version of a page.

This was accepted because the project's routing, sitemap and SEO surface were built around a
single-URL-per-page model from the start, and language-prefixed routing is a routing-layer change,
not a copy change — it touches every `<Route>`, every internal `<Link>`, and the canonical-URL logic
in `PageSeo`. Fixing it requires introducing a language segment into the route tree, updating every
internal link to be language-aware, generating per-language `hreflang` alternates, and deciding
whether language-prefixed URLs are canonical or the existing bare URLs remain canonical with `x-default`.

## Translation editor covers a subset of the translatable text

The public site renders its text from the bundled locale files (`frontend/src/i18n/locales/*.json`).
The back-office "Multilinguisme" screen does not replace that bundle — it publishes per-key
*overrides*, served by `GET /api/public/translations/{lang}`, applied on top of the bundle at load
time. Only keys that have a row in the `site_translations` table are editable there at all; a key
without a row simply renders from the bundle, which is not a defect, just outside the editor's current
reach. As of this check, the table holds 604 French rows, 616 English, 616 Dutch and 666 German
distinct keys, against 1,210 total keys in the French bundle (the reference locale) — so roughly half
the translatable surface is editable through the admin UI today, and the rest requires a code change
and redeploy to alter.

This was accepted because populating the remaining rows is pure data entry (writing out every
remaining key/value pair per language) with no design work behind it, and was deliberately deferred in
favor of feature work before submission. Closing the gap requires backfilling the missing rows — either
by hand or with a one-off script that seeds a row per untranslated key per language — with no code
change needed beyond that.

## Interpolation placeholders in overrides are not validated

Nothing checks that an edited translation value keeps the interpolation parameters the original text
relied on. If an admin edits a text and removes `{{count}}` or `{{companyName}}` from it, the
corresponding value silently disappears for visitors — the override still saves and publishes; it just
renders with a hole in it. This is called out at the top of `MultilingualSettings.tsx` as an assumed
limitation of the current editor, not something that was missed.

It was left unresolved because the editor's underlying save path treats every override as an opaque
string; validating placeholder integrity means diffing each edited value's `{{...}}` tokens against the
original key's tokens before allowing the save, which is validation logic that does not exist yet.
Resolving it requires adding that comparison to the save path (client-side warning, and ideally a
server-side rejection) before an edit reaches the published table.

## Atom-feed review permalinks do not resolve to an anchor

The Atom feed (`AtomFeedService`) builds each review entry's permalink as `{origin}/#review-{id}`
(`AtomFeedService.java`). The public reviews wall (`ReviewsSection.tsx`) renders each card as
`<div key={r.id}>` with no matching `id="review-{id}"` attribute in the DOM. Following a feed
permalink today lands on the reviews section in general (via the page's own `id="reviews"` anchor) but
the browser has no `id="review-{id}"` element to scroll to for that specific review.

This was accepted because the feed was built to satisfy the semantic-web/linked-data requirement of
having a stable, dereferenceable identifier per review, which the current URL already provides even
without a working in-page anchor — the identifier is correct, only the anchor scroll behavior is
missing. Resolving it requires adding `id={`review-${r.id}`}` to each review card's root element in
`ReviewsSection.tsx`.

## Client-side rendering limits what crawlers see per page

The frontend is a Vite/React single-page app with no server-side rendering or static prerendering —
nginx serves one `index.html` with a fallback for all routes. Per-page `<title>` and meta description
tags are written at runtime by `PageSeo.tsx`, deliberately by direct DOM manipulation
(`document.title`, managed `<meta>` nodes) rather than `react-helmet-async`, specifically so the tags
still land correctly even if that library's reconciler broke — but they are still written after the
JavaScript bundle executes, not present in the HTML actually served. A crawler that does not execute
JavaScript sees a single generic title/description for every route; only a crawler with a JS-executing
renderer (Googlebot's second wave, for example) sees the per-page values.

This was accepted as consistent with the project's SPA architecture — introducing SSR or static
prerendering (e.g. Vite's SSG mode, or a prerendering step in the build) is a build-pipeline change
larger than the SEO benefit justified for this deliverable. Resolving it properly requires either
server-side rendering or a prerendering step that emits static HTML per route with the correct
title/meta tags already inlined.

## goQR.me third-party QR code generation

QR codes shown on pay-on-collection orders and in transactional emails are not generated locally —
they are requested from `api.qrserver.com` (goQR.me), a service outside the EU. Each request exposes
the order reference and the requesting device's IP address to that provider. This is disclosed in the
privacy policy (`legal.privacy.qrBody` in the locale files) along with the legal basis (contract
performance, not consent) and the two moments the request happens: viewing the order detail page, and
the recipient's mail client loading images in a transactional email.

This was accepted because local QR generation is a small, isolated piece of work relative to the rest
of the project, and outsourcing it to a public API was the fastest path to a working feature. The
privacy policy text itself already states the intended fix: local generation, which would remove the
external transfer entirely. Resolving it requires adding a QR-generation library to the backend (or a
frontend one, if generated client-side) and replacing the `api.qrserver.com` image URL with a
locally-rendered image or a data URI.

## Back-office error messages are French-only

`Messages.java` resolves client-facing error text (authentication, order rules, slot booking, reviews,
passwords, contact) into the visitor's language from `messages*.properties`. Error messages on
staff-only paths — an employee rescheduling an appointment, the admin back-office, backups — remain
hardcoded in French. This is a documented, scoped decision in `Messages.java`'s own class Javadoc, not
an oversight: those paths' only audience is francophone staff, and translating them would widen the
surface of a locale-sensitive change for no benefit to any user.

Resolving it — if a non-French-speaking staff member is ever hired — requires moving those literals
into the same `messages*.properties` resolution path already used for client-facing text.

## Structured-data opening hours are static

The `openingHoursSpecification` block in `frontend/index.html` is hardcoded (Monday–Friday 09:00–18:00,
Saturday 09:00–13:00), while the hours shown in the footer and on the contact page come from the weekly
schedule an administrator edits in the settings screen. The two match only until the schedule is edited;
after that, crawlers reading the JSON-LD see the old hours.

This was accepted because the static block is deliberately readable without JavaScript, and the frontend
has no server-side rendering to regenerate it from the database. Resolving it requires either emitting the
JSON-LD from stored data at build or request time (prerendering or SSR), or updating `index.html` by hand
whenever the hours change.
