import { Env, HttpError, now } from "./util";

/**
 * Verifies Firebase ID tokens (RS256) with Google's published keys — the app's existing sign-in is reused, so the
 * backend never sees passwords. Owner endpoints additionally require an allow-listed, verified email.
 */
export interface Caller { uid: string; email?: string; owner: boolean; dev: boolean }

const JWKS_URL = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
let jwks: { keys: JsonWebKey[]; fetched: number } | null = null;

async function keys(): Promise<JsonWebKey[]> {
  if (jwks && now() - jwks.fetched < 3_600_000) return jwks.keys;
  const r = await fetch(JWKS_URL);
  if (!r.ok) throw new HttpError(503, "auth_keys_unavailable");
  const j = (await r.json()) as { keys: JsonWebKey[] };
  jwks = { keys: j.keys, fetched: now() };
  return j.keys;
}

function b64url(s: string): Uint8Array {
  const b = atob(s.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((s.length + 3) % 4));
  return Uint8Array.from(b, (c) => c.charCodeAt(0));
}

export async function verifyFirebaseToken(token: string, projectId: string): Promise<{ uid: string; email?: string; emailVerified: boolean }> {
  const [h, p, s] = token.split(".");
  if (!h || !p || !s) throw new HttpError(401, "bad_token");
  const header = JSON.parse(new TextDecoder().decode(b64url(h)));
  const payload = JSON.parse(new TextDecoder().decode(b64url(p)));
  if (header.alg !== "RS256") throw new HttpError(401, "bad_alg");
  const jwk = (await keys()).find((k: any) => k.kid === header.kid);
  if (!jwk) throw new HttpError(401, "unknown_key");
  const key = await crypto.subtle.importKey("jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]);
  const ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, b64url(s), new TextEncoder().encode(`${h}.${p}`));
  if (!ok) throw new HttpError(401, "bad_signature");
  const t = Math.floor(now() / 1000);
  if (payload.aud !== projectId || payload.iss !== `https://securetoken.google.com/${projectId}`) throw new HttpError(401, "wrong_project");
  if (payload.exp < t - 30 || payload.iat > t + 300 || !payload.sub) throw new HttpError(401, "expired");
  return { uid: payload.sub, email: payload.email, emailVerified: payload.email_verified === true };
}

export async function caller(req: Request, env: Env, required = true): Promise<Caller | null> {
  // Local test mode (wrangler dev with .dev.vars): identity from headers. Never enabled in production.
  if (env.DEV_AUTH === "1" && env.ENVIRONMENT !== "production" && req.headers.get("x-dev-uid")) {
    const email = req.headers.get("x-dev-email") ?? undefined;
    return { uid: req.headers.get("x-dev-uid")!, email, owner: !!email && owners(env).includes(email.toLowerCase()), dev: true };
  }
  const h = req.headers.get("authorization") ?? "";
  if (!h.startsWith("Bearer ")) { if (required) throw new HttpError(401, "no_token"); return null; }
  const v = await verifyFirebaseToken(h.slice(7), env.FIREBASE_PROJECT_ID);
  const owner = v.emailVerified && !!v.email && owners(env).includes(v.email.toLowerCase());
  return { uid: v.uid, email: v.email, owner, dev: false };
}

export function owners(env: Env): string[] {
  return (env.OWNER_EMAILS || "").split(",").map((s) => s.trim().toLowerCase()).filter(Boolean);
}

export function requireOwner(c: Caller | null): Caller {
  if (!c?.owner) throw new HttpError(403, "owner_only");
  return c;
}
