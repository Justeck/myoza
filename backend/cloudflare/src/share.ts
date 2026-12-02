import { Env, HttpError, body, json, now } from "./util";
import { Caller } from "./auth";

/**
 * Private share links: a user sends one of their own templates (recipe, workout, programme, exercise, meal, supplement)
 * to someone else. The link is unguessable (128-bit token), opens only inside Myoza for a signed-in user, expires and can
 * be revoked. Only the template payload is stored — never diaries, history, body data or medications.
 */
const KINDS = new Set(["EXERCISE", "WORKOUT", "PROGRAMME", "RECIPE", "MEAL", "MEAL_PLAN", "SUPPLEMENT"]);
const TTL_MS = 90 * 86_400_000;
const MAX_PAYLOAD = 48_000;

function token(): string {
  const b = new Uint8Array(16); crypto.getRandomValues(b);
  // base64url without padding: 22 characters.
  return btoa(String.fromCharCode(...b)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export async function create(req: Request, env: Env, c: Caller): Promise<Response> {
  const s = await body<{ kind: string; title: string; payload: unknown; appVersion?: string }>(req, MAX_PAYLOAD + 2_000);
  if (!KINDS.has(s.kind) || !s.title || s.title.length > 120 || s.payload === undefined) throw new HttpError(400, "bad_request");
  const payload = JSON.stringify(s.payload);
  if (payload.length > MAX_PAYLOAD) throw new HttpError(413, "too_large");
  const day = await env.DB.prepare("SELECT COUNT(*) AS n FROM shares WHERE uid = ? AND created_at > ?").bind(c.uid, now() - 86_400_000).first<{ n: number }>();
  if ((day?.n ?? 0) >= 50) throw new HttpError(429, "too_many_shares");
  const t = token();
  const at = now();
  await env.DB.prepare("INSERT INTO shares (token, uid, kind, title, payload, created_at, expires_at, opens) VALUES (?, ?, ?, ?, ?, ?, ?, 0)")
    .bind(t, c.uid, s.kind, s.title.slice(0, 120), payload, at, at + TTL_MS).run();
  return json({ token: t, url: `https://myoza.app/s/${t}`, expiresAt: at + TTL_MS });
}

export async function open(env: Env, c: Caller, t: string): Promise<Response> {
  if (!/^[A-Za-z0-9_-]{22}$/.test(t)) throw new HttpError(404, "not_found");
  const r = await env.DB.prepare("SELECT uid, kind, title, payload, created_at AS createdAt, expires_at AS expiresAt, revoked FROM shares WHERE token = ?")
    .bind(t).first<{ uid: string; kind: string; title: string; payload: string; createdAt: number; expiresAt: number; revoked: number }>();
  if (!r || r.revoked) throw new HttpError(404, "not_found");
  if (r.expiresAt < now()) throw new HttpError(410, "expired");
  if (r.uid !== c.uid) await env.DB.prepare("UPDATE shares SET opens = opens + 1 WHERE token = ?").bind(t).run();
  return json({ kind: r.kind, title: r.title, payload: JSON.parse(r.payload), createdAt: r.createdAt, expiresAt: r.expiresAt, mine: r.uid === c.uid });
}

export async function revoke(env: Env, c: Caller, t: string): Promise<Response> {
  const res = await env.DB.prepare("UPDATE shares SET revoked = 1 WHERE token = ? AND uid = ?").bind(t, c.uid).run();
  if (!res.meta.changes) throw new HttpError(404, "not_found");
  return json({ ok: true });
}

export async function mine(env: Env, c: Caller): Promise<Response> {
  const r = await env.DB.prepare("SELECT token, kind, title, created_at AS createdAt, expires_at AS expiresAt, opens FROM shares WHERE uid = ? AND revoked = 0 AND expires_at > ? ORDER BY created_at DESC LIMIT 100")
    .bind(c.uid, now()).all();
  return json({ shares: r.results });
}

/** Expired links are deleted by the cron sweep (payloads are not kept longer than needed). */
export async function purgeExpired(env: Env): Promise<void> {
  await env.DB.prepare("DELETE FROM shares WHERE expires_at < ? OR revoked = 1").bind(now() - 7 * 86_400_000).run();
}
