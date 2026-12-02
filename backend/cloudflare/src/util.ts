export interface Env {
  DB: D1Database;
  FIREBASE_PROJECT_ID: string;
  OWNER_EMAILS: string;          // comma separated
  OPENAI_API_KEY?: string;       // secret (server-side only)
  DEV_AUTH?: string;             // "1" only in .dev.vars for local tests — never set in production
  ENVIRONMENT: string;           // "development" | "production"
  MIN_APP_BUILD?: string;        // oldest app build allowed to use the API (raise only for security/billing breaks)
  LATEST_APP_BUILD?: string;     // newest released build (apps below it see a gentle "update available")
  LATEST_APP_VERSION?: string;   // e.g. "0.5.1"
}

export class HttpError extends Error {
  constructor(public status: number, public code: string, message?: string) { super(message ?? code); }
}

const CORS = {
  "access-control-allow-origin": "*",
  "access-control-allow-headers": "authorization, content-type, x-dev-uid, x-dev-email, x-myoza-build, x-myoza-data",
  "access-control-allow-methods": "GET, POST, PUT, DELETE, OPTIONS",
};

export function json(data: unknown, status = 200, extra: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(data), { status, headers: { "content-type": "application/json; charset=utf-8", ...CORS, ...extra } });
}

export function preflight(): Response { return new Response(null, { status: 204, headers: CORS }); }

export function id(prefix: string): string {
  const b = new Uint8Array(12); crypto.getRandomValues(b);
  return prefix + "_" + [...b].map((x) => x.toString(16).padStart(2, "0")).join("");
}

export const now = () => Date.now();
export const utcDay = (t = Date.now()) => new Date(t).toISOString().slice(0, 10);

export async function body<T>(req: Request, maxBytes = 64_000): Promise<T> {
  const text = await req.text();
  if (text.length > maxBytes) throw new HttpError(413, "too_large");
  try { return JSON.parse(text) as T; } catch { throw new HttpError(400, "bad_json"); }
}

export async function sha256(s: string): Promise<string> {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return [...new Uint8Array(d)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

export async function audit(env: Env, actor: string, action: string, target?: string, detail?: unknown) {
  await env.DB.prepare("INSERT INTO audit (id, at, actor, action, target, detail) VALUES (?, ?, ?, ?, ?, ?)")
    .bind(id("au"), now(), actor, action, target ?? null, detail === undefined ? null : JSON.stringify(detail)).run();
}
