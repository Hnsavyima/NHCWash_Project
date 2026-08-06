import { AUTH_TOKEN_KEY } from "./authStorage";

const baseUrl = () => (import.meta.env.VITE_API_BASE_URL || "").replace(/\/$/, "");

/** Langues gérées par le back-end (bundles messages*.properties). */
const SUPPORTED_LANGS = ["fr", "en", "nl", "de"] as const;

/**
 * Langue courante, envoyée en `Accept-Language` sur chaque appel pour que le back-end traduise ses
 * messages d'erreur (connexion, règles de commande, réservation de créneau…). Sans cet en-tête, une
 * interface en néerlandais affichait « Email ou mot de passe incorrect ».
 *
 * Lue depuis la clé i18next dans localStorage plutôt que via un import du module i18n : cela évite de
 * coupler la couche réseau à l'initialisation d'i18next (et donc de la charger dans les tests unitaires
 * de services qui n'en ont pas besoin). i18next maintient cette clé à jour à chaque changement de langue
 * — c'est le même `lookupLocalStorage: 'i18nextLng'` déclaré dans src/i18n/index.ts.
 */
function currentLang(): string | null {
  try {
    const stored = localStorage.getItem("i18nextLng");
    const base = stored?.trim().slice(0, 2).toLowerCase();
    if (base && (SUPPORTED_LANGS as readonly string[]).includes(base)) return base;
  } catch {
    // localStorage indisponible (mode privé strict, environnement de test).
  }
  // Aucun en-tête plutôt qu'un « fr » en dur : sans Accept-Language, le back-end applique la langue par
  // défaut du site. Annoncer « fr » revenait à réclamer du français au nom d'un visiteur dont on ignore
  // la langue, ce qui écrasait le réglage de l'administrateur dès que le stockage était inaccessible.
  return null;
}

export class ApiError extends Error {
  constructor(
    message: string,
    public status: number,
    public body?: unknown,
    /** Endpoint that failed, e.g. "POST /orders" — helps pinpoint which call was rejected. */
    public endpoint?: string
  ) {
    super(message);
    this.name = "ApiError";
  }
}

/** Human-readable fallback when body is empty (common with HTTP/2 + empty statusText). */
function fallbackMessage(status: number, statusText: string): string {
  const st = statusText?.trim();
  if (st) return `${status} ${st}`;
  const map: Record<number, string> = {
    400: "Bad Request",
    401: "Unauthorized — vérifiez email et mot de passe, ou jeton expiré",
    403: "Forbidden — accès refusé (rôle ou ressource)",
    404: "Not Found",
    409: "Conflict",
    422: "Validation error",
    500: "Internal Server Error",
  };
  return map[status] ?? `HTTP ${status}`;
}

export function extractErrorMessage(data: unknown, status: number, statusText: string): string {
  if (typeof data === "string" && data.trim()) {
    const s = data.trim();
    // Avoid dumping full HTML error pages
    if (s.startsWith("<!") || s.startsWith("<html")) {
      return fallbackMessage(status, statusText);
    }
    return s.length > 500 ? `${s.slice(0, 200)}…` : s;
  }
  if (data && typeof data === "object") {
    const o = data as Record<string, unknown>;
    // Spring Boot / ProblemDetail (RFC 7807)
    if (typeof o.detail === "string" && o.detail.trim()) return o.detail;
    if (typeof o.title === "string" && o.title.trim()) return o.title;
    if (typeof o.message === "string" && o.message.trim()) return o.message;
    if (typeof o.error === "string" && o.error.trim()) return o.error;
    // Validation errors
    const errs = o.errors;
    if (Array.isArray(errs) && errs.length > 0) {
      const first = errs[0] as Record<string, unknown>;
      if (typeof first.defaultMessage === "string") return first.defaultMessage as string;
      if (typeof first.message === "string") return first.message as string;
    }
  }
  return fallbackMessage(status, statusText);
}

async function parseBody(res: Response): Promise<unknown> {
  if (res.status === 204) return undefined;
  const len = res.headers.get("content-length");
  if (len === "0") return undefined;
  const text = await res.text();
  if (!text) return undefined;
  const ct = res.headers.get("content-type") || "";
  // Toute variante JSON, y compris les suffixes structurés de la RFC 6839. `application/problem+json`
  // (le ProblemDetail RFC 7807 que Spring renvoie pour chaque ResponseStatusException) ne contient PAS
  // la sous-chaîne "application/json" : un simple includes() laissait donc ces réponses sous forme de
  // texte brut, et extractErrorMessage renvoyait le document entier. L'utilisateur voyait le JSON.
  if (/^(?:application|text)\/(?:[\w.+-]+\+)?json\b/i.test(ct)) {
    try {
      return JSON.parse(text) as unknown;
    } catch {
      return text;
    }
  }
  return text;
}

export type ApiRequestOptions = RequestInit & { skipAuth?: boolean };

export async function apiRequest<T>(path: string, options: ApiRequestOptions = {}): Promise<T> {
  const base = baseUrl();
  if (!path.startsWith("http") && !base) {
    throw new Error(
      "VITE_API_BASE_URL is not set. Add frontend/.env with VITE_API_BASE_URL=http://localhost:8080/api and restart the Vite dev server."
    );
  }

  const { skipAuth, headers: initHeaders, ...rest } = options;
  const headers = new Headers(initHeaders);

  const hasBody = rest.body !== undefined && rest.body !== null;
  const isFormData = typeof FormData !== "undefined" && rest.body instanceof FormData;
  if (hasBody && typeof rest.body === "string" && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  if (isFormData) {
    headers.delete("Content-Type");
  }

  if (!skipAuth) {
    const token = localStorage.getItem(AUTH_TOKEN_KEY);
    if (token) headers.set("Authorization", `Bearer ${token}`);
  }

  // Laisse un appelant surcharger explicitement l'en-tête ; sinon on annonce la langue de l'interface.
  const lang = currentLang();
  if (lang && !headers.has("Accept-Language")) headers.set("Accept-Language", lang);

  const url = path.startsWith("http") ? path : `${base}${path.startsWith("/") ? "" : "/"}${path}`;
  const res = await fetch(url, { ...rest, headers });
  const data = await parseBody(res);

  if (!res.ok) {
    const msg = extractErrorMessage(data, res.status, res.statusText);
    throw new ApiError(msg, res.status, data, `${(rest.method || "GET").toUpperCase()} ${path}`);
  }

  return data as T;
}

/** Authenticated GET returning raw binary (e.g. PDF). */
export async function apiRequestBlob(path: string, options: Omit<ApiRequestOptions, "body"> = {}): Promise<Blob> {
  const base = baseUrl();
  if (!path.startsWith("http") && !base) {
    throw new Error(
      "VITE_API_BASE_URL is not set. Add frontend/.env with VITE_API_BASE_URL=http://localhost:8080/api and restart the Vite dev server."
    );
  }

  const { skipAuth, headers: initHeaders, ...rest } = options;
  const headers = new Headers(initHeaders);

  if (!skipAuth) {
    const token = localStorage.getItem(AUTH_TOKEN_KEY);
    if (token) headers.set("Authorization", `Bearer ${token}`);
  }

  // Laisse un appelant surcharger explicitement l'en-tête ; sinon on annonce la langue de l'interface.
  const lang = currentLang();
  if (lang && !headers.has("Accept-Language")) headers.set("Accept-Language", lang);

  const url = path.startsWith("http") ? path : `${base}${path.startsWith("/") ? "" : "/"}${path}`;
  const res = await fetch(url, { ...rest, headers });

  if (!res.ok) {
    const text = await res.text();
    let data: unknown = text;
    const ct = res.headers.get("content-type") || "";
    if (text && ct.includes("application/json")) {
      try {
        data = JSON.parse(text) as unknown;
      } catch {
        data = text;
      }
    }
    const msg = extractErrorMessage(data, res.status, res.statusText);
    throw new ApiError(msg, res.status, data, `${(rest.method || "GET").toUpperCase()} ${path}`);
  }

  return res.blob();
}
