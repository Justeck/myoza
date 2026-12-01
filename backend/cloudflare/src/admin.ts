import { Env, HttpError, audit, body, id, json, now, sha256, utcDay } from "./util";
import { Caller } from "./auth";
import { DEFAULT_PRICING, fromMicro, monthlyAllowanceEur, netOf, pricing, savePricing, toMicro } from "./pricing";

/** Owner console API. Aggregates only: no diaries, health data or credentials are ever exposed (none are stored). */
export async function overview(env: Env): Promise<Response> {
  const p = await pricing(env);
  const month = utcDay().slice(0, 7);
  const monthStart = Date.parse(month + "-01T00:00:00Z");
  const q = async <T>(sql: string, ...b: unknown[]) => (await env.DB.prepare(sql).bind(...b).first<T>())!;
  const plans = await env.DB.prepare("SELECT plan, COUNT(*) AS n FROM accounts GROUP BY plan").all<{ plan: string; n: number }>();
  const spend = await env.DB.prepare(
    "SELECT pillar, model, SUM(cost_micro) AS micro, COUNT(*) AS calls FROM usage WHERE status = 'SETTLED' AND at >= ? GROUP BY pillar, model",
  ).bind(monthStart).all<{ pillar: string; model: string; micro: number; calls: number }>();
  const purchases = await env.DB.prepare(
    "SELECT kind, COUNT(*) AS n, SUM(price_micro) AS gross FROM purchases WHERE state = 'VERIFIED' AND created_at >= ? GROUP BY kind",
  ).bind(monthStart).all<{ kind: string; n: number; gross: number }>();
  const gross = purchases.results.reduce((s, r) => s + (r.gross ?? 0), 0);
  const net = netOf(p, fromMicro(gross));
  const aiCost = fromMicro(spend.results.reduce((s, r) => s + (r.micro ?? 0), 0));
  const infra = fromMicro((await q<{ m: number }>("SELECT COALESCE(SUM(micro),0) AS m FROM costs WHERE month = ?", month)).m);
  const today = await q<{ m: number }>("SELECT COALESCE(SUM(CASE WHEN status='RESERVED' THEN reserved_micro ELSE cost_micro END),0) AS m FROM usage WHERE day = ?", utcDay());
  const subs = purchases.results.find((r) => r.kind === "SUBSCRIPTION")?.n ?? 0;
  const pendingByKind = await env.DB.prepare("SELECT kind, status, COUNT(*) AS n FROM submissions WHERE status IN ('PENDING','TRIAGED','IN_REVIEW','APPROVED','STAGED') GROUP BY kind, status").all();
  const perUser = await env.DB.prepare(
    "SELECT uid, SUM(cost_micro) AS micro FROM usage WHERE status='SETTLED' AND at >= ? AND uid NOT LIKE 'owner:%' GROUP BY uid ORDER BY micro DESC LIMIT 200",
  ).bind(monthStart).all<{ uid: string; micro: number }>();
  const dist = perUser.results.map((r) => fromMicro(r.micro));
  const pct = (k: number) => (dist.length ? dist[Math.min(dist.length - 1, Math.floor((1 - k) * dist.length))] : 0);
  return json({
    month, plans: plans.results,
    revenue: { grossEur: fromMicro(gross), netEur: round(net), byKind: purchases.results.map((r) => ({ ...r, gross: fromMicro(r.gross ?? 0) })) },
    ai: { costEur: round(aiCost), byPillarModel: spend.results.map((r) => ({ ...r, eur: round(fromMicro(r.micro)) })), todayEur: round(fromMicro(today.m)), dailyCapEur: p.dailyGlobalCapEur },
    infraEur: infra,
    contribution: { eur: round(net - aiCost - infra), perSubscriberEur: subs ? round((net - aiCost - infra) / subs) : null },
    usageDistributionEur: { p50: pct(0.5), p90: pct(0.9), p99: pct(0.99), max: dist[0] ?? 0, users: dist.length },
    unitEconomics: { priceEur: p.subscriptionPriceEur, netEur: round(netOf(p, p.subscriptionPriceEur)), allowanceEur: round(monthlyAllowanceEur(p)), opCostEur: p.opCostEur, targetContributionEur: p.targetContributionEur },
    submissions: pendingByKind.results,
  });
}

const round = (x: number) => Math.round(x * 100) / 100;

export async function listSubmissions(req: Request, env: Env): Promise<Response> {
  const u = new URL(req.url);
  const status = u.searchParams.get("status") ?? "TRIAGED";
  const kind = u.searchParams.get("kind");
  const rows = await env.DB.prepare(
    `SELECT s.*, (SELECT COUNT(*) FROM submissions x WHERE x.cluster = s.cluster) AS cluster_size FROM submissions s
     WHERE s.status = ? ${kind ? "AND s.kind = ?" : ""} ORDER BY cluster_size DESC, s.created_at LIMIT 200`,
  ).bind(...(kind ? [status, kind] : [status])).all();
  // uid is pseudonymous; it is shown only as a short hash so reviewers never see account identifiers.
  const out = await Promise.all(rows.results.map(async (r: any) => ({ ...r, uid: (await sha256(r.uid)).slice(0, 8) })));
  return json({ items: out });
}

export async function actOnSubmission(req: Request, env: Env, c: Caller, sid: string): Promise<Response> {
  const a = await body<{ action: "approve" | "reject" | "archive" | "stage" | "review" | "edit"; payload?: unknown; title?: string; note?: string; cluster?: boolean }>(req);
  const map: Record<string, string> = { approve: "APPROVED", reject: "REJECTED", archive: "ARCHIVED", stage: "STAGED", review: "IN_REVIEW" };
  const s = await env.DB.prepare("SELECT * FROM submissions WHERE id = ?").bind(sid).first<any>();
  if (!s) throw new HttpError(404, "not_found");
  const t = now();
  if (a.action === "edit") {
    await env.DB.prepare("UPDATE submissions SET payload = COALESCE(?, payload), title = COALESCE(?, title), owner_note = COALESCE(?, owner_note), updated_at = ? WHERE id = ?")
      .bind(a.payload === undefined ? null : JSON.stringify(a.payload), a.title ?? null, a.note ?? null, t, sid).run();
  } else {
    const st = map[a.action]; if (!st) throw new HttpError(400, "bad_action");
    // Optionally apply the same decision to the whole duplicate cluster (e.g. reject 300 identical requests at once).
    const where = a.cluster ? "cluster = ? AND status IN ('PENDING','TRIAGED','IN_REVIEW')" : "id = ?";
    await env.DB.prepare(`UPDATE submissions SET status = ?, owner_note = COALESCE(?, owner_note), updated_at = ? WHERE ${where}`).bind(st, a.note ?? null, t, a.cluster ? s.cluster : sid).run();
  }
  await audit(env, c.email ?? c.uid, "submission." + a.action, sid, { cluster: !!a.cluster });
  return json({ ok: true });
}

/** Builds a draft release from all STAGED submissions (the owner decides when to publish). */
export async function createRelease(req: Request, env: Env, c: Caller): Promise<Response> {
  const r = await body<{ title: string; notes?: string; minAppVersion?: number }>(req);
  const staged = await env.DB.prepare("SELECT id, kind, title, payload, ai_verdict FROM submissions WHERE status = 'STAGED'").all<any>();
  if (!staged.results.length) throw new HttpError(400, "nothing_staged");
  const last = await env.DB.prepare("SELECT COALESCE(MAX(version), 0) AS v FROM releases").first<{ v: number }>();
  const version = (last?.v ?? 0) + 1;
  const items = staged.results.map((s: any) => {
    let payload = JSON.parse(s.payload);
    try { const v = JSON.parse(s.ai_verdict ?? "null"); if (v?.clean_payload_json) payload = JSON.parse(v.clean_payload_json); } catch { /* keep original */ }
    return { kind: s.kind, id: `official:${s.kind.toLowerCase()}:${s.id}`, title: s.title, payload };
  });
  const pkg = JSON.stringify({ format: "myoza-content", version, createdAt: now(), items });
  const rid = id("rl");
  await env.DB.prepare("INSERT INTO releases (id, version, title, notes, status, min_app_version, package, sha256, created_at) VALUES (?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?)")
    .bind(rid, version, r.title || `Content ${version}`, r.notes ?? null, r.minAppVersion ?? 1, pkg, await sha256(pkg), now()).run();
  await env.DB.prepare("UPDATE submissions SET release_id = ?, updated_at = ? WHERE status = 'STAGED'").bind(rid, now()).run();
  await audit(env, c.email ?? c.uid, "release.create", rid, { version, items: items.length });
  return json({ ok: true, id: rid, version, items: items.length });
}

export async function publishRelease(env: Env, c: Caller, rid: string, rollback = false): Promise<Response> {
  const r = await env.DB.prepare("SELECT * FROM releases WHERE id = ?").bind(rid).first<any>();
  if (!r) throw new HttpError(404, "not_found");
  if (rollback) {
    await env.DB.prepare("UPDATE releases SET status = 'ROLLED_BACK' WHERE id = ?").bind(rid).run();
  } else {
    await env.DB.prepare("UPDATE releases SET status = 'PUBLISHED', published_at = ? WHERE id = ?").bind(now(), rid).run();
    await env.DB.prepare("UPDATE submissions SET status = 'PUBLISHED', updated_at = ? WHERE release_id = ?").bind(now(), rid).run();
  }
  await audit(env, c.email ?? c.uid, rollback ? "release.rollback" : "release.publish", rid, { version: r.version });
  return json({ ok: true });
}

export async function getPricing(env: Env) { return json({ pricing: await pricing(env), defaults: DEFAULT_PRICING }); }

export async function putPricing(req: Request, env: Env, c: Caller) {
  const p = await body<Record<string, unknown>>(req);
  const saved = await savePricing(env, p as any, c.email ?? c.uid);
  await audit(env, c.email ?? c.uid, "pricing.update", "pricing", p);
  return json({ ok: true, pricing: saved, allowanceEur: round(monthlyAllowanceEur(saved)) });
}

export async function upsertPromotion(req: Request, env: Env, c: Caller) {
  const p = await body<{ id?: string; name: string; kind: string; eur?: number; days?: number; active?: boolean; startsAt?: number; endsAt?: number; maxRedemptions?: number }>(req);
  const pid = p.id ?? id("pr");
  await env.DB.prepare(`INSERT INTO promotions (id, name, kind, micro, days, active, starts_at, ends_at, max_redemptions, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    ON CONFLICT(id) DO UPDATE SET name=excluded.name, kind=excluded.kind, micro=excluded.micro, days=excluded.days, active=excluded.active, starts_at=excluded.starts_at, ends_at=excluded.ends_at, max_redemptions=excluded.max_redemptions`)
    .bind(pid, p.name, p.kind, toMicro(p.eur ?? 0), p.days ?? 0, p.active ? 1 : 0, p.startsAt ?? null, p.endsAt ?? null, p.maxRedemptions ?? null, now()).run();
  await audit(env, c.email ?? c.uid, "promotion.upsert", pid, p);
  return json({ ok: true, id: pid });
}

export async function listTable(env: Env, table: "promotions" | "releases" | "audit" | "feedback" | "costs") {
  const order = table === "audit" ? "at" : "created_at";
  const cols = table === "releases" ? "id, version, title, notes, status, min_app_version, sha256, created_at, published_at" : "*";
  const rows = await env.DB.prepare(`SELECT ${cols} FROM ${table} ORDER BY ${order} DESC LIMIT 300`).all();
  return json({ items: rows.results });
}

export async function addCost(req: Request, env: Env, c: Caller) {
  const r = await body<{ month: string; label: string; eur: number }>(req);
  await env.DB.prepare("INSERT INTO costs (id, month, label, micro, created_at) VALUES (?, ?, ?, ?, ?)").bind(id("co"), r.month, r.label, toMicro(r.eur), now()).run();
  await audit(env, c.email ?? c.uid, "cost.add", r.month, r);
  return json({ ok: true });
}

export async function loadOfficialIndex(req: Request, env: Env, c: Caller) {
  const r = await body<{ kind: string; items: { id: string; name: string }[] }>(req, 2_000_000);
  const { fold } = await import("./contrib");
  const stmts = r.items.map((i) => env.DB.prepare("INSERT OR REPLACE INTO official_index (kind, id, name, fold) VALUES (?, ?, ?, ?)").bind(r.kind, i.id, i.name, fold(i.name)));
  for (let k = 0; k < stmts.length; k += 80) await env.DB.batch(stmts.slice(k, k + 80));
  await audit(env, c.email ?? c.uid, "official_index.load", r.kind, { n: r.items.length });
  return json({ ok: true, n: r.items.length });
}
