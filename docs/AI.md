# AI integration

## Architecture (personal testing phase)
- **On-device keys** (option agreed in the consultation): the app calls the official provider APIs directly — OpenAI Responses API, Anthropic Messages API (`anthropic-version: 2026-10-21`, `output_config.format` structured outputs, server-side fallbacks on Opus/Sonnet 5.5), Google Gemini `generateContent` with `responseJsonSchema`.
- Keys are encrypted with an Android Keystore AES-GCM key (`ai/KeyStore.kt`), never logged, excluded from backups. Debug builds can read a developer key from `~/.myoza/secrets.properties`; **release builds never contain a key** — enter yours in Settings › AI coach.
- `AiService` = single gateway: model routing by task and tier, retries with backoff (max 3), local hourly rate guards per task (prevents loops), optional monthly soft limit, usage + cost ledger (`ai_usage` table, visible in Settings › AI coach).
- All outputs are strict JSON-schema structured outputs, decoded and validated locally; programme changes additionally pass `ProgrammeValidator` with the athlete's strict constraints before anything is applied. Every applied change creates a new reversible programme version.
- No AI call is required for anything core: progression, summaries, readiness, plans and the generator are deterministic and local.

## ChatGPT subscription vs API
ChatGPT Plus does **not** include API credits; API usage is billed separately. ChatGPT Pro/Business include a monthly API credit grant once the subscription is linked to an API organisation (credits expire monthly). See OpenAI Help: “API credits benefit for eligible ChatGPT subscriptions”.

## Model tiers (defaults; overridable)
| Task | Economy (OpenAI) | Max (OpenAI) | Economy (Claude) | Max (Claude) |
|---|---|---|---|---|
| Coach chat, onboarding | gpt-6-luna | gpt-6.2-sol | claude-haiku-5-5 | claude-sonnet-5-5 |
| Workout & weekly reports | gpt-6.2-sol | gpt-6.2-astra | claude-haiku-5-5 | claude-opus-5-5 |
| Programme design / adaptation | gpt-6.2-sol | gpt-6.2-astra | claude-sonnet-5-5 | claude-opus-5-5 |
Gemini ids are discovered from the provider's model list when a key is tested.

## Measured usage (real calls on the emulator, 1 Dec 2026)
| Call | Model | Input tok | Output tok | Cost |
|---|---|---|---|---|
| Post-workout report | gpt-6.2-sol | ~2,000 | ~880 | $0.0128 |
| Weekly report (Fri/Mon) | gpt-6.2-sol | ~2,340 | ~900 | $0.0109 |
| Coach chat message | gpt-6-luna | ~1,690 | ~310 | $0.0003 |

**Monthly estimate** (4 workouts/week ≈ 17 reports, 9 weekly reports, 30 chat messages, 1 programme adaptation):
- **Economy ≈ $0.35 / month**
- **Max ≈ $1.70 / month** (same token counts priced at gpt-6.2-astra / sol)
Prices for the gpt-6.x family were taken from published third-party price lists (OpenAI's pricing page was not reachable in research) — the in-app ledger shows actual cost per call. Report quality on Economy was reviewed and judged good (specific, data-grounded, refuses to invent weights); Max was not quality-compared.

## Future (commercial)
Move keys server-side behind an authenticated AI proxy (see `docs/BACKEND.md`), with per-tier quotas; the request/response contracts stay the same.
