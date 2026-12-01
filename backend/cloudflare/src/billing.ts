import { Env, HttpError, audit, body, json, now } from "./util";
import { Caller } from "./auth";
import { monthlyAllowanceEur, packCreditEur, pricing, toMicro, fromMicro } from "./pricing";
import { buckets, ensureAccount, grant } from "./ledger";

/**
 * Store purchases → grants. Never trusts the client: Google Play / App Store purchases must be verified with the
 * stores' server APIs (credentials are configured once the developer accounts exist — until then those platforms
 * answer 501). SANDBOX purchases exist only for development and are refused in production.
 * Idempotent: the purchase token is the primary key, so a duplicated or replayed event never grants twice.
 */
interface Verify { platform: "PLAY" | "APPSTORE" | "SANDBOX"; productId: string; purchaseToken: string; country?: string }

const SUBSCRIPTION = "myoza_ai_monthly";
const DAY = 86_400_000;

export async function verify(req: Request, env: Env, c: Caller): Promise<Response> {
  const v = await body<Verify>(req);
  if (!v.productId || !v.purchaseToken || v.purchaseToken.length > 600) throw new HttpError(400, "bad_request");
  await ensureAccount(env, c.uid, v.country);
  const existing = await env.DB.prepare("SELECT uid, state FROM purchases WHERE purchase_token = ?").bind(v.purchaseToken).first<{ uid: string; state: string }>();
  if (existing) {
    if (existing.uid !== c.uid) throw new HttpError(409, "token_owned_by_other_account");
    return json({ ok: true, duplicate: true, ...(await summary(env, c.uid)) });
  }
  if (v.platform === "SANDBOX") {
    if (env.ENVIRONMENT === "production") throw new HttpError(403, "sandbox_disabled");
  } else {
    // Real verification (Play Developer API purchases.subscriptionsv2 / products, App Store Server API) is wired
    // when the developer accounts and service credentials exist. Until then nothing is granted.
    throw new HttpError(501, "store_verification_not_configured");
  }
  const p = await pricing(env);
  const t = now();
  const isSub = v.productId === SUBSCRIPTION;
  const priceEur = isSub ? p.subscriptionPriceEur : p.creditPacks[v.productId];
  if (priceEur === undefined) throw new HttpError(400, "unknown_product");
  // Insert the purchase first (PK = token): concurrent duplicates fail here instead of granting twice.
  const ins = await env.DB.prepare(
    "INSERT OR IGNORE INTO purchases (purchase_token, uid, platform, product_id, kind, price_micro, currency, state, verified, created_at) VALUES (?, ?, ?, ?, ?, ?, 'EUR', 'VERIFIED', 1, ?)",
  ).bind(v.purchaseToken, c.uid, v.platform, v.productId, isSub ? "SUBSCRIPTION" : "CONSUMABLE", toMicro(priceEur), t).run();
  if (!ins.meta.changes) return json({ ok: true, duplicate: true, ...(await summary(env, c.uid)) });
  if (isSub) {
    // The allowance is fixed when the period is paid and never reduced during that period.
    await grant(env, c.uid, "SUBSCRIPTION", toMicro(monthlyAllowanceEur(p, v.country)), v.purchaseToken, t, t + 30 * DAY);
    await env.DB.prepare("UPDATE accounts SET plan = 'MANAGED' WHERE uid = ?").bind(c.uid).run();
  } else {
    await grant(env, c.uid, "CREDITS", toMicro(packCreditEur(p, priceEur, v.country)), v.purchaseToken, t, null);
  }
  await audit(env, c.uid, "purchase", v.productId, { platform: v.platform });
  return json({ ok: true, duplicate: false, ...(await summary(env, c.uid)) });
}

export async function summary(env: Env, uid: string) {
  const bs = await buckets(env, uid);
  const p = await pricing(env);
  const acct = await env.DB.prepare("SELECT plan, country FROM accounts WHERE uid = ?").bind(uid).first<{ plan: string; country: string | null }>();
  return {
    plan: acct?.plan ?? "FREE",
    remainingEur: fromMicro(bs.reduce((s, b) => s + b.remaining, 0)),
    buckets: bs.map((b) => ({ kind: b.kind, totalEur: fromMicro(b.micro), usedEur: fromMicro(b.used), remainingEur: fromMicro(b.remaining), periodEnd: b.periodEnd })),
    offer: { subscriptionPriceEur: p.subscriptionPriceEur, monthlyAllowanceEur: Math.round(monthlyAllowanceEur(p, acct?.country) * 100) / 100, creditPacks: p.creditPacks },
  };
}

export async function me(_req: Request, env: Env, c: Caller): Promise<Response> {
  await ensureAccount(env, c.uid);
  return json(await summary(env, c.uid));
}

/** Configurable promotion (e.g. managed-AI trial credit). One per account and per device. */
export async function redeem(req: Request, env: Env, c: Caller): Promise<Response> {
  const r = await body<{ promoId: string; deviceHash?: string }>(req);
  const promo = await env.DB.prepare("SELECT * FROM promotions WHERE id = ? AND active = 1").bind(r.promoId).first<any>();
  const t = now();
  if (!promo || (promo.starts_at && t < promo.starts_at) || (promo.ends_at && t > promo.ends_at)) throw new HttpError(404, "no_such_promotion");
  if (promo.max_redemptions && promo.redemptions >= promo.max_redemptions) throw new HttpError(410, "promotion_exhausted");
  const ins = await env.DB.prepare("INSERT OR IGNORE INTO redemptions (promo_id, uid, device_hash, at) VALUES (?, ?, ?, ?)").bind(promo.id, c.uid, r.deviceHash ?? null, t).run();
  if (!ins.meta.changes) throw new HttpError(409, "already_redeemed");
  await env.DB.prepare("UPDATE promotions SET redemptions = redemptions + 1 WHERE id = ?").bind(promo.id).run();
  if (promo.micro > 0) await grant(env, c.uid, promo.kind === "TRIAL_CREDIT" ? "TRIAL" : "PROMO", promo.micro, "promo:" + promo.id, t, promo.days ? t + promo.days * DAY : null);
  return json({ ok: true, ...(await summary(env, c.uid)) });
}
