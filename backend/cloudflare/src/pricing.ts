import { Env, now } from "./util";

/**
 * Commercial parameters (owner-configurable in the console; these are only defaults).
 * Allowance per paid month = net revenue − operating cost − target contribution, where
 * net revenue = price / (1 + VAT) × (1 − store fee). With €3.99, 22 % VAT, 15 % fee, €0.25 op cost and €0.50 target:
 * 3.99 / 1.22 × 0.85 = 2.78 → 2.78 − 0.25 − 0.50 = €2.03 of AI provider cost per month.
 */
export interface Pricing {
  subscriptionPriceEur: number;
  storeFeeRate: number;
  defaultVatRate: number;
  vatByCountry: Record<string, number>;
  opCostEur: number;
  targetContributionEur: number;
  usdToEur: number;
  /** Consumable credit packs: product id → customer price (EUR incl. VAT). Credit granted = cost only (no markup). */
  creditPacks: Record<string, number>;
  /** Global hard cap of provider spend per UTC day across all users (EUR). */
  dailyGlobalCapEur: number;
  /** Per-user cap per UTC day (abuse guard, EUR of provider cost). */
  dailyUserCapEur: number;
  /** Owner-side AI (contribution triage) per UTC day, inside the global cap (EUR). */
  dailyAdminCapEur: number;
  /** Per-user requests per minute. */
  perMinute: number;
  /** Model prices (USD per 1M input / output tokens). */
  modelPrices: Record<string, [number, number]>;
  /** Allowed models per slot (server decides; the app only asks for a slot). */
  slots: Record<string, string>;
}

export const DEFAULT_PRICING: Pricing = {
  subscriptionPriceEur: 3.99,
  storeFeeRate: 0.15,
  defaultVatRate: 0.22,
  vatByCountry: { IT: 0.22, DE: 0.19, FR: 0.20, ES: 0.21, NL: 0.21, GB: 0.20, US: 0.0, CH: 0.081, AT: 0.20, BE: 0.21, PT: 0.23, IE: 0.23 },
  opCostEur: 0.25,
  targetContributionEur: 0.5,
  usdToEur: 0.92,
  creditPacks: { "credits_199": 1.99, "credits_499": 4.99, "credits_999": 9.99 },
  dailyGlobalCapEur: 15,
  dailyUserCapEur: 1.5,
  dailyAdminCapEur: 1,
  perMinute: 20,
  modelPrices: { "gpt-6-luna": [0.10, 0.50], "gpt-6.2-sol": [2.0, 10.0], "gpt-6.2-astra": [5.0, 25.0] },
  slots: { cheap: "gpt-6-luna", mid: "gpt-6.2-sol", top: "gpt-6.2-astra" },
};

export async function pricing(env: Env): Promise<Pricing> {
  const row = await env.DB.prepare("SELECT value FROM config WHERE key = 'pricing'").first<{ value: string }>();
  return row ? { ...DEFAULT_PRICING, ...JSON.parse(row.value) } : DEFAULT_PRICING;
}

export async function savePricing(env: Env, p: Partial<Pricing>, by: string) {
  const merged = { ...(await pricing(env)), ...p };
  await env.DB.prepare("INSERT INTO config (key, value, updated_by, updated_at) VALUES ('pricing', ?, ?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_by = excluded.updated_by, updated_at = excluded.updated_at")
    .bind(JSON.stringify(merged), by, now()).run();
  return merged;
}

export const vat = (p: Pricing, country?: string | null) => (country && p.vatByCountry[country.toUpperCase()] !== undefined ? p.vatByCountry[country.toUpperCase()] : p.defaultVatRate);

/** Net revenue the owner keeps from a customer price (after VAT and the store's fee). */
export const netOf = (p: Pricing, priceEur: number, country?: string | null) => (priceEur / (1 + vat(p, country))) * (1 - p.storeFeeRate);

/** Monthly AI allowance (EUR of provider cost) for a subscriber in [country]. Never negative. */
export function monthlyAllowanceEur(p: Pricing, country?: string | null): number {
  return Math.max(0, netOf(p, p.subscriptionPriceEur, country) - p.opCostEur - p.targetContributionEur);
}

/** Provider cost a credit pack buys: exactly what is left after VAT and the store fee (no profit markup). */
export const packCreditEur = (p: Pricing, priceEur: number, country?: string | null) => netOf(p, priceEur, country);

export function costEur(p: Pricing, model: string, inTok: number, outTok: number): number {
  const [i, o] = p.modelPrices[model] ?? [5, 25];
  return ((inTok * i + outTok * o) / 1e6) * p.usdToEur;
}

export const toMicro = (eur: number) => Math.round(eur * 1_000_000);
export const fromMicro = (m: number) => m / 1_000_000;
