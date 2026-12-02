# AI integration

## Architecture
- **Myoza AI (default):** the app calls the Worker gateway (`api.myoza.app/v1/ai/respond`) with the user's Firebase ID token and a model *slot*; provider keys live only on the server, and every request is reserved and settled in the allowance ledger (see `docs/BACKEND.md`, costs in `docs/AI_COSTS.md`).
- **Own key (BYOK, secondary):** the original on-device path below stays available for users who prefer their own provider account.

### Own-key details
- **On-device keys** (option agreed in the consultation): the app calls the official provider APIs directly — OpenAI Responses API, Anthropic Messages API (`anthropic-version: 2026-10-21`, `output_config.format` structured outputs, server-side fallbacks on Opus/Sonnet 5.5), Google Gemini `generateContent` with `responseJsonSchema`.
- Keys are encrypted with an Android Keystore AES-GCM key (`ai/KeyStore.kt`), never logged, excluded from backups. Debug builds can read a developer key from `~/.myoza/secrets.properties`; **release builds never contain a key** — enter yours in Settings › AI coach.
- `AiService` = single gateway: model routing by task and tier, retries with backoff (max 3), local hourly rate guards per task (prevents loops), optional monthly soft limit, usage + cost ledger (`ai_usage` table, visible in Settings › AI coach).
- All outputs are strict JSON-schema structured outputs, decoded and validated locally; programme changes additionally pass `ProgrammeValidator` with the athlete's strict constraints before anything is applied. Every applied change creates a new reversible programme version.
- No AI call is required for anything core: progression, summaries, readiness, plans and the generator are deterministic and local.

## ChatGPT subscription vs API
ChatGPT Plus does **not** include API credits; API usage is billed separately. ChatGPT Pro/Business include a monthly API credit grant once the subscription is linked to an API organisation (credits expire monthly). See OpenAI Help: “API credits benefit for eligible ChatGPT subscriptions”.

## Always the latest models (live discovery)
`ModelCatalog` reads each provider's live Models API (OpenAI `/v1/models`, Anthropic `/v1/models`, Gemini `models.list`) when a key is saved/tested, at app start and from background maintenance whenever the last check is older than 24 h, and immediately if a call fails because a model was retired (HTTP 404 → refresh → retry). `ModelRules` (core/domain, unit-tested) maps model families to slots and picks the **newest release** for each:

| Slot | OpenAI | Claude | Gemini |
|---|---|---|---|
| Cheap | Luna (`gpt-6-luna`) | Haiku (`claude-haiku-5-5`) | Hydrogen (`gemini-4-hydrogen`) |
| Balanced | Sol (`gpt-6.2-sol`) | Sonnet (`claude-sonnet-5-5`) | Neon (`gemini-4-neon`) |
| Top | Astra (`gpt-6.2-astra`) | Fable (`claude-fable-5-2`) | Carbon (`gemini-4-carbon`) |

Ids shown are what the lists contain on 1 Dec 2026. A newer generation of a known family (e.g. `gemini-4.5-hydrogen`, `gpt-7-luna`, `claude-haiku-6`) is adopted automatically. A brand-new family name in the newest generation is classified once by the cheapest model (cheap / balanced / top / skip; "skip" is re-asked after 14 days). Dominated lines are never chosen (Terra, Opus, Argon — Argon now costs the same as Carbon). Snapshots, previews, TTS/image/embedding variants and access-restricted models (e.g. `gpt-6-cyber`, Mythos) are ignored. Settings › AI coach shows the models in use, when they were last checked, and a **Check for new models** button.

## Task routing (be cheap unless it matters)
| Complexity | Tasks | Economy | Max | Effort |
|---|---|---|---|---|
| Simple | coach chat (first pass), morning brief, exercise Q&A/setup, onboarding, key test, model classification | Cheap | Cheap | low |
| Nuanced | post-workout & weekly reports, coach chat when the cheap model escalates | Balanced | **Top** | low / medium |
| Complex | programme design & adaptation | Balanced | **Top** | medium / high |

Coach chat always starts on the cheapest model; its structured reply has an `escalate` flag that it sets only for questions needing judgement (programme changes, pain/injury, plateaus, conflicting data, weight strategy). Then the same conversation is re-answered by the balanced (Economy) or top (Max) model. Gemini 3+/4 models get `thinkingConfig.thinkingLevel` = effort (Hydrogen/Neon otherwise default to "high" thinking, billed as output).

## AI features
- **Post-workout report**, **Friday/Monday weekly reports**, **coach chat** (with validated programme proposals), **AI onboarding**, **programme design**.
- **Morning brief** (new, cheapest model, ≤ 1 call/day on training days, respects "Automatic AI reports"): 2 sentences + up to 3 focus targets from your last numbers and recovery data (only with health-data consent). Shown on Today and inside the 05:45 morning notification. Never invents weights.
- **Ask the coach about an exercise** (new, Library › exercise, cheapest model): "Set it up for my body" (cached per exercise and language, so it is paid once) and free questions answered with your recent sets for that exercise; pain questions are told to stop and get checked.

- **Machine scan** (new, cheapest model + provider web search): in Library › exercise › Add machine, take or choose up to 4 photos (name plate, weight stack, settings). The model reads the labels, looks up the manufacturer/model specs online and fills name, manufacturer, model, visible seat/back/pad settings, increments and stack range. It only fills empty fields (the default exercise name counts as empty) and never guesses; unknown values stay blank. Tested: Technogym Selection 900 Leg Press photos → name, brand, seat 7, 5 kg steps in ~15 s.
- **Scale scan** (new, same routing): in Weigh-in › New scale, photos of the scale/box/label → brand + model (or "Likely model — please check" when only the logo is visible), the measurements that model reports (ticked automatically), extra metrics and key specs with the source site. Tested: Withings photo → Body Smart, 9 metrics, specs from withings.com.
- Web search is the provider's own tool (OpenAI `web_search`, Anthropic `web_search_20250305` on Haiku / `web_search_20260209` on newer models, Gemini `google_search`). If a model/account rejects search, the call is retried from the photos alone. The ledger adds ~$0.01 per scan for search on top of tokens.
- **Progress photos are NOT sent to any AI.** The optional "Analyse photos (on device)" uses ML Kit subject segmentation (model delivered by Google Play services on first use) and pose detection on the phone: background removed, torso upright and scaled to the same size/position, colour and brightness matched to one reference, 900×1200 on a neutral background. Originals are kept; an "Aligned / Original" switch and a side-by-side compare (first photo vs selected) are on the Body screen.

## Prices used for the ledger (USD per 1M tokens, standard, checked 1 Dec 2026)
gpt-6-luna 0.10/0.50 · gpt-6.1-terra 1/5 · gpt-6.2-sol 2/10 · gpt-6.2-astra 8/40 · claude-haiku-5-5 0.10/0.50 · claude-sonnet-5-5 2/10 · claude-opus-5-5 4/20 · claude-fable-5-2 8/40 · gemini-4-hydrogen 1.50/7.50 · gemini-4-neon 3/15 · gemini-4-carbon 4/20 · gemini-4-argon 4/20. Unknown ids are priced like the newest priced model of the same family. Sources: OpenAI pricing page, Anthropic model catalogue, Google AI Studio model pages (Carbon/Argon prices doubled on 1 Dec 2026).

## Measured usage (real calls, 1 Dec 2026)
| Call | Model | Input tok | Output tok | Cost |
|---|---|---|---|---|
| Post-workout report | gpt-6.2-sol | ~2,000 | ~880 | $0.0128 |
| Weekly report (Fri/Mon) | gpt-6.2-sol | ~2,340 | ~900 | $0.0109 |
| Coach chat, simple | gpt-6-luna | ~1,600 | ~150–550 | $0.0002–0.0004 |
| Coach chat, escalated (Economy) | gpt-6.2-sol | ~1,740 | ~340 | $0.0068 |
| Coach chat, escalated (Max) | gpt-6.2-astra | ~1,890 | ~240 | $0.0248 |
| Morning brief | gpt-6-luna | ~880 | ~110 | $0.0001 |
| Exercise setup | gpt-6-luna | ~675 | ~150 | $0.0001 |

**Monthly estimate** (shown live in the app; 4 workouts/week, morning briefs, weekly reports, ~30 chat messages with ~6 escalations, 1 programme review): ChatGPT **Economy ≈ $0.44**, **Max ≈ $1.70**. Gemini 4 and Claude estimates appear in the app for the selected provider (Gemini 4 is pricier: even Hydrogen costs 15× Luna).

## Managed AI
Done in 0.5.0: keys server-side behind the authenticated gateway with allowance, caps and ledger; the request/response contracts stayed the same (`AiProvider.MYOZA`).
