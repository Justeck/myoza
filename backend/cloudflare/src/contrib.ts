import { Env, HttpError, body, id, json, now, sha256 } from "./util";
import { Caller } from "./auth";
import { costEur, pricing, toMicro } from "./pricing";
import { reserve, settle, fail } from "./ledger";

/**
 * Contributions: reusable templates users created (exercises, workouts, recipes, meals, foods/products, supplements).
 * Only the template payload arrives here — never history, diaries, body data or goals (the app strips them).
 */
interface Submission { kind: string; title: string; payload: unknown; originId?: string; barcode?: string; locale?: string; appVersion?: string }

const KINDS = new Set(["EXERCISE", "WORKOUT", "PROGRAMME", "FOOD", "RECIPE", "MEAL", "MEAL_PLAN", "SUPPLEMENT"]);

export function fold(s: string) {
  return s.normalize("NFD").replace(/\p{M}+/gu, "").toLowerCase().replace(/[^\p{L}\p{N}]+/gu, " ").trim();
}

/** Coarse duplicate cluster: same kind + barcode, or same kind + sorted significant words of the title. */
export function clusterKey(kind: string, title: string, barcode?: string | null) {
  if (barcode) return `${kind}:bc:${barcode}`;
  const words = fold(title).split(" ").filter((w) => w.length > 2 && !["the", "with", "and", "con", "per", "alla", "della", "di"].includes(w)).sort();
  return `${kind}:${words.join("-")}`;
}

export async function submit(req: Request, env: Env, c: Caller): Promise<Response> {
  const s = await body<Submission>(req, 40_000);
  if (!KINDS.has(s.kind) || !s.title || s.title.length > 120 || s.payload === undefined) throw new HttpError(400, "bad_request");
  const day = await env.DB.prepare("SELECT COUNT(*) AS n FROM submissions WHERE uid = ? AND created_at > ?").bind(c.uid, now() - 86_400_000).first<{ n: number }>();
  if ((day?.n ?? 0) >= 100) throw new HttpError(429, "too_many_submissions");
  const payload = JSON.stringify(s.payload);
  const hash = await sha256(s.kind + payload);
  const t = now();
  const res = await env.DB.prepare(
    `INSERT OR IGNORE INTO submissions (id, uid, kind, title, payload, hash, origin_id, barcode, locale, app_version, status, cluster, created_at, updated_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?, ?)`,
  ).bind(id("sb"), c.uid, s.kind, s.title.slice(0, 120), payload, hash, s.originId ?? null, s.barcode ?? null, s.locale ?? null, s.appVersion ?? null,
    clusterKey(s.kind, s.title, s.barcode), t, t).run();
  return json({ ok: true, duplicate: !res.meta.changes });
}

export async function feedback(req: Request, env: Env, c: Caller | null): Promise<Response> {
  const f = await body<{ category: string; original: string; prompt?: string; appVersion?: string; locale?: string }>(req, 20_000);
  if (!f.original || f.original.length > 4000) throw new HttpError(400, "bad_request");
  await env.DB.prepare("INSERT INTO feedback (id, uid, category, original, prompt, app_version, locale, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
    .bind(id("fb"), c?.uid ?? null, (f.category || "idea").slice(0, 20), f.original, f.prompt?.slice(0, 8000) ?? null, f.appVersion ?? null, f.locale ?? null, now()).run();
  return json({ ok: true });
}

const TRIAGE_SCHEMA = {
  type: "object", additionalProperties: false,
  required: ["clean_title", "clean_payload_json", "novelty", "duplicate_of", "relevance", "quality", "issues", "summary"],
  properties: {
    clean_title: { type: "string" },
    clean_payload_json: { type: "string" },
    novelty: { type: "string", enum: ["duplicate", "variant", "new"] },
    duplicate_of: { type: "string" },
    relevance: { type: "number" },
    quality: { type: "number" },
    issues: { type: "array", items: { type: "string" } },
    summary: { type: "string" },
  },
};

/**
 * AI triage (cron): cleans each pending submission, compares it with official content and earlier submissions in the
 * same cluster, and records a verdict for the owner. Nothing is ever published automatically.
 */
export async function triage(env: Env, limit = 8): Promise<number> {
  if (!env.OPENAI_API_KEY) return 0;
  const p = await pricing(env);
  const pending = await env.DB.prepare("SELECT * FROM submissions WHERE status = 'PENDING' ORDER BY created_at LIMIT ?").bind(limit).all<any>();
  let done = 0;
  for (const s of pending.results) {
    const words = fold(s.title).split(" ").filter((w: string) => w.length > 2).slice(0, 4);
    const similar = words.length
      ? await env.DB.prepare(`SELECT id, name FROM official_index WHERE kind = ? AND (${words.map(() => "fold LIKE ?").join(" OR ")}) LIMIT 15`).bind(s.kind, ...words.map((w: string) => `%${w}%`)).all<any>()
      : { results: [] };
    const siblings = await env.DB.prepare("SELECT title FROM submissions WHERE cluster = ? AND id != ? LIMIT 10").bind(s.cluster, s.id).all<any>();
    const model = p.slots.cheap;
    const input = [{ role: "user", content: [{ type: "input_text", text: JSON.stringify({ kind: s.kind, title: s.title, locale: s.locale, payload: JSON.parse(s.payload), official_similar: similar.results, other_submissions_same_cluster: siblings.results.map((x: any) => x.title) }).slice(0, 24_000) }] }];
    let usageId: string | null = null;
    try {
      ({ usageId } = await reserve(env, { ...p, dailyUserCapEur: p.dailyGlobalCapEur }, "owner:triage", "triage", "ADMIN", model, costEur(p, model, 8000, 1500)));
    } catch { break; }  // global cap or no admin budget: stop for now
    try {
      const r = await fetch("https://api.openai.com/v1/responses", {
        method: "POST", headers: { authorization: `Bearer ${env.OPENAI_API_KEY}`, "content-type": "application/json" },
        body: JSON.stringify({
          model, store: false, reasoning: { effort: "low" }, max_output_tokens: 1500, input,
          instructions: "You review user contributions for the Myoza fitness+nutrition app. Clean the title (proper casing, no emoji, clear name), fix obvious typos/units in the payload without inventing data, and return the cleaned payload as JSON text. Compare with official_similar and other submissions: novelty=duplicate if it is the same thing as an official item (put its id in duplicate_of), variant if a meaningful variation, new otherwise. relevance and quality 0-1. issues: concrete problems (missing nutrients, unsafe instructions, copyrighted text, personal data, spam). summary: one sentence for the owner.",
          text: { format: { type: "json_schema", name: "triage", schema: TRIAGE_SCHEMA, strict: true } },
        }),
      });
      if (!r.ok) { await fail(env, usageId); continue; }
      const out = (await r.json()) as any;
      const text = (out.output ?? []).filter((o: any) => o.type === "message").flatMap((o: any) => o.content ?? []).map((x: any) => x.text ?? "").join("");
      await settle(env, usageId, out.usage?.input_tokens ?? 0, out.usage?.output_tokens ?? 0, toMicro(costEur(p, model, out.usage?.input_tokens ?? 0, out.usage?.output_tokens ?? 0)));
      await env.DB.prepare("UPDATE submissions SET status = 'TRIAGED', ai_verdict = ?, updated_at = ? WHERE id = ?").bind(text, now(), s.id).run();
      done++;
    } catch {
      if (usageId) await fail(env, usageId);
    }
  }
  return done;
}
