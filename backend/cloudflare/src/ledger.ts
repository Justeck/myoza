import { Env, HttpError, id, now, utcDay } from "./util";
import { Pricing, toMicro } from "./pricing";

/**
 * Server-authoritative AI ledger. Every request reserves its worst-case cost before calling a provider and is
 * settled with the real cost afterwards. Buckets are charged in order: subscription allowance → trial/promo →
 * purchased credits (oldest first). Caps: per-user per minute, per-user per day, global per day.
 */
export interface Bucket { id: string; kind: string; micro: number; used: number; remaining: number; periodEnd: number | null }

export async function buckets(env: Env, uid: string, t = now()): Promise<Bucket[]> {
  const rows = await env.DB.prepare(
    `SELECT g.id, g.kind, g.micro, g.period_end AS periodEnd,
       COALESCE((SELECT SUM(CASE WHEN u.status = 'RESERVED' THEN u.reserved_micro ELSE u.cost_micro END) FROM usage u WHERE u.grant_id = g.id), 0) AS used
     FROM grants g WHERE g.uid = ? AND g.period_start <= ? AND (g.period_end IS NULL OR g.period_end > ?)
     ORDER BY CASE g.kind WHEN 'SUBSCRIPTION' THEN 0 WHEN 'TRIAL' THEN 1 WHEN 'PROMO' THEN 2 ELSE 3 END, g.created_at`,
  ).bind(uid, t, t).all<{ id: string; kind: string; micro: number; used: number; periodEnd: number | null }>();
  return rows.results.map((r) => ({ ...r, remaining: Math.max(0, r.micro - r.used) }));
}

export async function reserve(env: Env, p: Pricing, uid: string, task: string, pillar: string, model: string, estimateEur: number): Promise<{ usageId: string; bucket: Bucket }> {
  const t = now();
  const day = utcDay(t);
  const est = toMicro(estimateEur);
  const recent = await env.DB.prepare("SELECT COUNT(*) AS n FROM usage WHERE uid = ? AND at > ?").bind(uid, t - 60_000).first<{ n: number }>();
  if ((recent?.n ?? 0) >= p.perMinute) throw new HttpError(429, "rate_limited");
  const spent = await env.DB.prepare(
    `SELECT COALESCE(SUM(CASE WHEN status = 'RESERVED' THEN reserved_micro ELSE cost_micro END), 0) AS total,
            COALESCE(SUM(CASE WHEN uid = ? THEN (CASE WHEN status = 'RESERVED' THEN reserved_micro ELSE cost_micro END) ELSE 0 END), 0) AS mine
     FROM usage WHERE day = ?`,
  ).bind(uid, day).first<{ total: number; mine: number }>();
  if ((spent?.total ?? 0) + est > toMicro(p.dailyGlobalCapEur)) throw new HttpError(503, "global_cap_reached");
  if ((spent?.mine ?? 0) + est > toMicro(p.dailyUserCapEur)) throw new HttpError(429, "daily_user_cap");
  const bs = await buckets(env, uid, t);
  const bucket = bs.find((b) => b.remaining >= est) ?? bs.filter((b) => b.remaining > 0).sort((a, b) => b.remaining - a.remaining)[0];
  if (!bucket) throw new HttpError(402, "no_allowance");
  const usageId = id("us");
  await env.DB.prepare(
    "INSERT INTO usage (id, uid, at, day, task, pillar, provider, model, reserved_micro, grant_id, status) VALUES (?, ?, ?, ?, ?, ?, 'openai', ?, ?, ?, 'RESERVED')",
  ).bind(usageId, uid, t, day, task, pillar, model, est, bucket.id).run();
  return { usageId, bucket };
}

/**
 * System (owner-side) work such as contribution triage: no user allowance is involved, but the global daily cap and a
 * separate admin cap still apply, and every request is recorded in the same ledger (pillar ADMIN).
 */
export async function reserveSystem(env: Env, p: Pricing, task: string, model: string, estimateEur: number): Promise<string> {
  const t = now();
  const day = utcDay(t);
  const est = toMicro(estimateEur);
  const spent = await env.DB.prepare(
    `SELECT COALESCE(SUM(CASE WHEN status = 'RESERVED' THEN reserved_micro ELSE cost_micro END), 0) AS total,
            COALESCE(SUM(CASE WHEN pillar = 'ADMIN' THEN (CASE WHEN status = 'RESERVED' THEN reserved_micro ELSE cost_micro END) ELSE 0 END), 0) AS admin
     FROM usage WHERE day = ?`,
  ).bind(day).first<{ total: number; admin: number }>();
  if ((spent?.total ?? 0) + est > toMicro(p.dailyGlobalCapEur)) throw new HttpError(503, "global_cap_reached");
  if ((spent?.admin ?? 0) + est > toMicro(p.dailyAdminCapEur ?? 1)) throw new HttpError(429, "admin_cap_reached");
  const usageId = id("us");
  await env.DB.prepare("INSERT INTO usage (id, uid, at, day, task, pillar, provider, model, reserved_micro, grant_id, status) VALUES (?, 'system', ?, ?, ?, 'ADMIN', 'openai', ?, ?, NULL, 'RESERVED')")
    .bind(usageId, t, day, task, model, est).run();
  return usageId;
}

export async function settle(env: Env, usageId: string, inTok: number, outTok: number, costMicro: number) {
  await env.DB.prepare("UPDATE usage SET status = 'SETTLED', in_tokens = ?, out_tokens = ?, cost_micro = ? WHERE id = ?").bind(inTok, outTok, costMicro, usageId).run();
}

export async function fail(env: Env, usageId: string) {
  await env.DB.prepare("UPDATE usage SET status = 'FAILED', cost_micro = 0 WHERE id = ?").bind(usageId).run();
}

/** Reservations older than 10 minutes were never settled (worker crash): release them. */
export async function sweep(env: Env) {
  await env.DB.prepare("UPDATE usage SET status = 'FAILED', cost_micro = 0 WHERE status = 'RESERVED' AND at < ?").bind(now() - 600_000).run();
}

export async function grant(env: Env, uid: string, kind: string, micro: number, source: string, periodStart: number, periodEnd: number | null) {
  const gid = id("gr");
  await env.DB.prepare("INSERT INTO grants (id, uid, kind, micro, period_start, period_end, source, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
    .bind(gid, uid, kind, micro, periodStart, periodEnd, source, now()).run();
  return gid;
}

export async function ensureAccount(env: Env, uid: string, country?: string | null) {
  await env.DB.prepare("INSERT INTO accounts (uid, created_at, country, last_seen) VALUES (?, ?, ?, ?) ON CONFLICT(uid) DO UPDATE SET last_seen = excluded.last_seen, country = COALESCE(excluded.country, accounts.country)")
    .bind(uid, now(), country ?? null, now()).run();
  const a = await env.DB.prepare("SELECT blocked FROM accounts WHERE uid = ?").bind(uid).first<{ blocked: number }>();
  if (a?.blocked) throw new HttpError(403, "blocked");
}
