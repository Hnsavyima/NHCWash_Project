import { isStaff } from "./roles";

/** Spring Security role strings as returned by the API / JWT. */
export function getPostLoginPath(roles: string[] | undefined | null): string {
  if (isStaff(roles)) return "/backoffice";
  return "/dashboard";
}

/**
 * Sanitize a post-login return destination. Accepts only INTERNAL app routes (relative paths starting
 * with a single "/") and rejects open redirects (absolute/external URLs, protocol-relative `//`, schemes,
 * backslash tricks, `..`). The destination page is responsible for its own role/permission handling.
 *
 * {@code /dashboard} paths keep a whitelisted subset of query params: {@code preselect} and {@code service}
 * (numeric ids only), plus {@code download=invoice} (used by the "download invoice" email deep link). Any
 * other internal route (e.g. the {@code /review} "leave a review" flow, or future flows) is honored
 * path-only — query/hash are dropped for safety.
 */
export function safeInternalRedirectTarget(redirect: string | null | undefined): string | null {
  if (redirect == null || redirect === "") return null;
  const t = redirect.trim();
  if (!t.startsWith("/") || t.startsWith("//")) return null;
  if (t.includes("://") || t.includes("\\")) return null;

  const hashIndex = t.indexOf("#");
  const withoutHash = hashIndex === -1 ? t : t.slice(0, hashIndex);
  const qIndex = withoutHash.indexOf("?");
  const pathOnly = qIndex === -1 ? withoutHash : withoutHash.slice(0, qIndex);
  if (pathOnly.includes("..")) return null;

  // Non-/dashboard internal routes are honored path-only (unknown params dropped).
  if (pathOnly !== "/dashboard" && !pathOnly.startsWith("/dashboard/")) {
    return pathOnly;
  }

  if (qIndex === -1) {
    return pathOnly;
  }
  const queryString = withoutHash.slice(qIndex + 1);
  const incoming = new URLSearchParams(queryString);
  const out = new URLSearchParams();
  const pre = incoming.get("preselect");
  const svc = incoming.get("service");
  if (pre && /^\d+$/.test(pre)) {
    out.set("preselect", pre);
  }
  if (svc && /^\d+$/.test(svc)) {
    out.set("service", svc);
  }
  if (incoming.get("download") === "invoice") {
    out.set("download", "invoice");
  }
  const qs = out.toString();
  return qs ? `${pathOnly}?${qs}` : pathOnly;
}

export function sanitizeServiceIdParam(service: string | null | undefined): string | null {
  if (service == null || service === "") return null;
  const s = service.trim();
  if (!/^\d+$/.test(s)) return null;
  return s;
}

/**
 * Where to send the user after a successful login (or when already authenticated on /login).
 * A valid internal return destination (`redirect`) takes PRIORITY over the role-based default for ALL
 * roles — the destination page enforces its own permissions. Without a return destination, staff go to
 * the back-office and clients to their dashboard (unchanged behavior). The `service` id convenience
 * (→ `preselect`) applies only to `/dashboard` order-flow destinations.
 */
export function buildPostLoginDestination(
  roles: string[] | undefined | null,
  redirect: string | null | undefined,
  service: string | null | undefined
): string {
  const path = safeInternalRedirectTarget(redirect);
  if (!path) {
    return getPostLoginPath(roles);
  }
  const isDashboardPath = path === "/dashboard" || path.startsWith("/dashboard");
  const sid = sanitizeServiceIdParam(service);
  if (!sid || !isDashboardPath) {
    return path;
  }
  if (path.includes("preselect=") || path.includes("service=")) {
    return path;
  }
  const sep = path.includes("?") ? "&" : "?";
  return `${path}${sep}preselect=${encodeURIComponent(sid)}`;
}
