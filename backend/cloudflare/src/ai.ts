import { Env, HttpError, body, json } from "./util";
import { Caller } from "./auth";
import { costEur, pricing, toMicro, fromMicro } from "./pricing";
import { buckets, ensureAccount, fail, reserve, settle } from "./ledger";

/**
 * Managed-AI gateway. Provider keys live only here (Worker secret). The app asks for a *slot* (cheap/mid/top) and a
 * task; the server picks the model, reserves the worst-case cost, calls the provider and settles the real cost.
 */
interface AiRequest {
  task: string;
  pillar?: "FITNESS" | "NUTRITION";
  slot?: "cheap" | "mid" | "top";
  effort?: "low" | "medium" | "high";
  instructions?: string;
  input: unknown[];                 // OpenAI Responses "input" items (text + base64 images)
  schema?: Record<string, unknown>; // JSON schema for structured output
  schemaName?: string;
  maxOutputTokens?: number;
  webSearch?: boolean;
  country?: string;
}

const MAX_OUT = 4000;

/** Rough token estimate for the reservation (≈ 4 chars/token; images ≈ 1,100 tokens each at detail=low/auto). */
function estimateInputTokens(r: AiRequest): number {
  const text = JSON.stringify({ i: r.instructions ?? "", x: r.input }).replace(/"data:image\/[a-z]+;base64,[A-Za-z0-9+/=]+"/g, "");
  const images = (JSON.stringify(r.input).match(/data:image\//g) ?? []).length;
  return Math.ceil(text.length / 4) + images * 1100;
}

export async function respond(req: Request, env: Env, c: Caller): Promise<Response> {
  const r = await body<AiRequest>(req, 8_000_000);
  if (!r.task || !Array.isArray(r.input) || r.input.length === 0) throw new HttpError(400, "bad_request");
  if (!env.OPENAI_API_KEY) throw new HttpError(503, "provider_not_configured");
  const p = await pricing(env);
  await ensureAccount(env, c.uid, r.country);
  const model = p.slots[r.slot ?? "cheap"] ?? p.slots.cheap;
  const maxOut = Math.min(r.maxOutputTokens ?? 1200, MAX_OUT);
  const estimate = costEur(p, model, estimateInputTokens(r), maxOut) + (r.webSearch ? 0.01 * p.usdToEur : 0);
  const { usageId } = await reserve(env, p, c.uid, r.task.slice(0, 40), r.pillar ?? "FITNESS", model, estimate);
  const payload: Record<string, unknown> = {
    model, input: r.input, store: false, max_output_tokens: maxOut,
    reasoning: { effort: r.effort ?? "low" },
    ...(r.instructions ? { instructions: r.instructions } : {}),
    ...(r.schema ? { text: { format: { type: "json_schema", name: r.schemaName ?? "out", schema: r.schema, strict: true } } } : {}),
    ...(r.webSearch ? { tools: [{ type: "web_search" }] } : {}),
  };
  let res: Response;
  try {
    res = await fetch("https://api.openai.com/v1/responses", {
      method: "POST", headers: { authorization: `Bearer ${env.OPENAI_API_KEY}`, "content-type": "application/json" }, body: JSON.stringify(payload),
    });
  } catch (e) {
    await fail(env, usageId); throw new HttpError(502, "provider_unreachable");
  }
  if (!res.ok) {
    await fail(env, usageId);
    const status = res.status === 429 ? 503 : 502;
    throw new HttpError(status, "provider_error", `provider HTTP ${res.status}`);
  }
  const out = (await res.json()) as any;
  const inTok = out.usage?.input_tokens ?? 0;
  const outTok = out.usage?.output_tokens ?? 0;
  const searches = (out.output ?? []).filter((o: any) => o.type === "web_search_call").length;
  const cost = toMicro(costEur(p, model, inTok, outTok) + searches * 0.01 * p.usdToEur);
  await settle(env, usageId, inTok, outTok, cost);
  const text = (out.output ?? []).filter((o: any) => o.type === "message").flatMap((o: any) => o.content ?? []).map((x: any) => x.text ?? "").join("");
  const remaining = (await buckets(env, c.uid)).reduce((s, b) => s + b.remaining, 0);
  return json({ text, model, usage: { input: inTok, output: outTok }, costEur: fromMicro(cost), remainingEur: fromMicro(remaining) });
}
