# Myoza — master backlog

Single source of truth for everything agreed and still outstanding. Nothing here is dropped when new scope arrives; new scope is appended.
Status (2026-12-02): building and verifying; competitor research + cross-platform plan proposed in docs/strategy/ (owner approved research with premium trials on a burner Google account; all optional items authorised).

## Decisions on record

| Topic | Decision (date) |
|---|---|
| Name / package | **Myoza**, applicationId `app.myoza` (2026-12-01). Migration must not lose data (cloud backup → new package → restore, watch too; old app removed only after verification). Firebase moved to project `myoza-app` on 2026-12-02 (accounts with original user ids and password hashes, Firestore copied and verified). |
| Free tier | Everything that runs economically on-device stays free forever: workout tracking, exercise guides, watch, programme creation, local progression, food tracking, recipes, local recommendations, analytics. Cancelling never locks a user out of their own records. |
| BYOK | Kept for OpenAI / Claude / Gemini, no Myoza fee, Economy + Max tiers. Smaller but clearly accessible section in onboarding and Settings. No Myoza pricing shown on the BYOK path. |
| Managed AI | Subscription, intended **€3.99/month** on Google Play and App Store, covers fitness + nutrition AI. Includes a monthly AI allowance sized so each regular subscriber leaves **≥ €0.50 contribution profit** after VAT, store commission, AI cost and attributable operating cost. Parameters (VAT per region, store fee, op-cost allocation, FX, provider prices, target profit) are configurable in the owner console. An allowance announced for a paid period is never reduced mid-period. |
| Extra usage | When the allowance runs out: buy AI credit packs (store consumables) priced at cost only (AI + VAT + store fee + direct incremental cost, no profit markup), switch to BYOK, wait for renewal, or keep using free features. **No automatic overage charges.** Usage, remaining allowance and top-up options always visible. |
| Payments | Native store billing only (Google Play Billing, Apple IAP). **No Stripe, no web/external payments.** Mock/sandbox until the owner joins the developer programmes (only when ship-ready, after months of personal testing; partita IVA decided then). |
| Promotions | Configurable (not hard-coded): introductory offers, seasonal discounts, promo credits, managed-AI trials (e.g. 2 months for 1). Subsidised trials only for users trying managed AI. Financial impact computed before any offer is activated. Earlier "€1 retail trial" becomes one configurable promotion. |
| Hosting | Cloudflare free plan (Workers + D1 + Pages + Access) for the managed-AI gateway, server-side ledger, admin console and website. Owner completes sign-up/password steps; dedicated spend-limited provider key for the gateway, server-side only. |
| Device testing | Wear-it session at home with light weights, owner tells me when; I script scenarios and monitor both devices live. |
| Nutrition depth | Calories + protein first; macros one tap; micronutrients in a detailed view; optional no-numbers mode. |
| Target autonomy | Weekly automatic adjustment within guardrails, explained, one-tap undo. |
| Planning | On-demand "what should I eat" (local, no AI) + optional week plan on request. |
| Pantry | No pantry; shopping list generated from plans only. |
| Supplements | Full module with the same care as food: database, doses, schedules, reminders, watch quick-log, macros, timing around workouts. Coach recommends evidence-based ones first; may also suggest promising, low-risk ones clearly labelled "not fully established yet". No brands pushed. |
| Medications / PEDs | No steroid or illegal-drug database. Users may log any custom medication privately, with user-set reminders like any other item (the app does nothing autonomously with them). The coach reads it and adapts training/nutrition expectations; no doses, cycles or sources; **not preachy** (no repeated supervision/bloodwork lectures). Prescribed treatments (TRT, GLP-1) supported. |
| Sharing | Private share links between users (no public browsing). Needs minimal report/abuse handling and terms. |
| Contributions | Sent automatically by default (templates only, never history/diary/body data), disclosed once at sign-up, global switch in Settings, per-item "keep private". No contributor credit or rewards. |
| AI triage | Every submission (workouts, exercises, meals, recipes, foods/products, supplements) is cleaned, normalised and compared to the existing database by AI; novel and relevant ones are prepared as candidate additions; owner has the final say per release. |
| Barcode | Kept: Open Food Facts + USDA Branded + on-device label OCR fallback; missing products saved for the user and sent to the Myoza review queue. |
| Recipes | Target: **thousands at launch**. All legally reusable collections (CC/public domain) + many original recipes filling gaps by diet/allergy/taste/cuisine/goal; nutrition always computed by the engine. No per-recipe credit lines; required attributions live only in one Credits screen. **No copying of non-public/copyrighted recipes** (owner asked twice; declined on legal grounds). |
| Recipe packs | No recipes bundled by default. Users download recipe packs by region (any number) or a world pack; downloaded packs work fully offline. Onboarding offers the user's region pack in one tap; without packs, suggestions use simple food combinations. Foods (generic database) and workouts/exercises are always bundled. |
| Offline & size | App ≤128 MB holds foods, exercises (with images), supplements. Post-install data packs (product text for regions/world) and images download separately; recipe images shown online and cached once viewed/selected; exercise images always bundled. |
| Market | Global from day one, no thin regions; 9 languages. |
| Safety | Minimal: calorie floors, disclaimers; no age-based restrictions beyond legal minimums. |
| Dev AI spend | Dedicated OpenAI project for the gateway; owner's ~€500/month subscription credits; gateway + scripts capped at **€15/day** during testing; new production key and limits before launch. |
| Domain | **myoza.app purchased by owner via Cloudflare (2026-12-01).** |
| Modules | Eating-out helper, alcohol & caffeine, fasting window, cycle-aware coaching — all included but progressive: hidden until relevant or enabled, home shows only what the user actually uses. |
| Domains / TM | `myoza.com` parked by a third party; `myoza.app/.io/.ai/.fit/.it/.eu`, `getmyoza.com` looked free (RDAP). No purchase without approval. USPTO: only "MYZO" (class 9) similar. |

## Open (to consult)

- **Nutrition & ecosystem expansion** (owner brief "MYOZA — EXPANDED NUTRITION, PERSONAL CONTENT AND PRODUCT ECOSYSTEM", 2026-12-01) — received; research in [NUTRITION_PLAN.md](NUTRITION_PLAN.md); consultation answered 2026-12-01 (decisions above); owner said "Yes, start" — in progress.

## Progress log (keep updated)

- 2026-12-01 · Rename to Myoza + `app.myoza` (Firebase app registered, project display name Myoza) · new two-tone M mark.
- 2026-12-01 · RepDB catalogue: 708 exercises (668 + 40 curated twins keep old ids), images bundled, texts in 9 languages
  (ar/de/es "common mistake" lines finishing after the AI cap reset), library search/filters/variations, custom exercises.
- 2026-12-01 · DB v2 (personal library, food diary, product cache) with migration test · nutrition domain + 13 tests.
- 2026-12-01 · Food tab MVP verified on the S24: generic DB 16,084 foods (USDA Foundation/SR/FNDDS + UK CoFID), search,
  portion sheet, logging (80 g pasta → 297 kcal), water, usual items, copy yesterday, barcode (OFF), label OCR, targets screen.
- Pending data: Ciqual (server 503, retry), AI common names for foods in 9 languages (scheduled after cap reset).
- Test devices: emulator too RAM-starved on this PC (16 GB, ~0 free) → testing on the S24 with a temporary QA account
  (`~/.myoza/qa-accounts.properties`), to be deleted after testing.

- 2026-12-02 · Watch Food page; Health Connect nutrition/hydration write; coach nutrition context; weekly check-in
  notification; no-numbers mode; private share links (Worker + app + web page); recipe import from a link; optional
  modules (drinks, fasting, eating out, cycle); Make it mine for workouts; food names in 9 languages complete;
  recipe packs rebuilding with 888 Myoza originals (source macros used where our estimate deviates >35%).

- 2026-12-02 (later) · Recipe packs live (1,861; African pack added; content_pipeline.py grows to ~2,500 within the daily cap);
  foods named in 9 languages; week plan + shopping list; saved meals; meal photo from gallery; Myoza Connect import/export
  incl. nutrition; Google sign-in code (hidden until enabled); official content releases; account deletion reaches the
  server; privacy policy + delete-account page; STORE.md; AI_COSTS.md; several sync/coach/triage bug fixes (see STATUS).

## Outstanding work (all preserved)

1. Rename + brand identity (premium), package migration, Firebase app for `app.myoza`.
2. Trademark/domain notes in docs.
3. RepDB (708 exercises) as canonical database — kept out of git, build-time import, premium-samples excluded, attribution "Exercise data by RepDB (repdb.co)".
4. Library search and filters; variations / alternatives.
5. Exercise media component (start/peak crossfade, main pose fallback, future paid animations); common mistake always visible, expandable guide.
6. Exercise texts in all 9 languages.
7. Manual programme editor and templates.
8. Local import matching (aliases, multilingual, fuzzy), AI only for ambiguous cases.
9. Custom exercises (marked unverified, no misleading images), AI-assisted metadata, consented submission to owner review queue, versioned content releases, no auto-publishing.
10. Local-first hybrid processing (≤128 MB package, local ≤50% of AI time at comparable quality) with benchmarks.
11. Owner/admin console: feedback, bugs, exercise requests, duplicates, releases, changelogs, AI spend, revenue, subscriptions/trials, promotions, pricing parameters, accounts, health, abuse, audit trail; no access to health data or credentials.
12. Managed-AI gateway with server-side keys and authoritative ledger; anti-abuse (device integrity, rate limits, anonymous trial).
13. Store billing abstraction (subscription + consumable credit packs), mock until store accounts exist.
14. BYOK as secondary path.
15. Website (free hosting).
16. Google sign-in (Apple later, with equivalent privacy login), anonymous/local-first start, linking, recovery, deletion, no-data-loss migration.
17. Store-readiness research applied (no programme registration yet).
18. Physical-device test campaign: sync both directions, HR, motion/rep detection, Health Connect/Samsung Health, background, timers, notifications, haptics, disconnects, battery, responsiveness, persistence/upgrades, realistic full workouts; emulators for regression.
19. Docs and blocker register kept current; real vs mock functionality clearly labelled.
20. Nutrition scope — see "Expansion" below.

## Expansion (added 2026-12-01; additive, nothing above is replaced)

Details, research and defaults: [NUTRITION_PLAN.md](NUTRITION_PLAN.md). Items marked (Q) wait for the owner's consultation answers.

**Nutrition**
- N1 Food database: USDA FDC (generic foods, public domain) + Ciqual / CoFID / other regional tables where licences allow + Open Food Facts for packaged products (ODbL kept as a separate layer). Compact bundled core, cached barcode lookups, optional regional packs. Provenance, raw vs cooked, missing ≠ zero.
- N2 Diary: barcode, search, recents/favourites/predicted meals, repeat meal, saved meals, quick-add, custom foods, natural-language logging (local parser first), label OCR (on-device), meal photo (AI recognition → database match → deterministic nutrition), user correction before saving, hydration.
- N3 Recipe/nutrition engine: deterministic per-ingredient calculation, servings, cooked weights/yields, densities, uncertainty ranges; shared by logging, recipes, imports, recommendations.
- N4 Recipe library (Q: sourcing): Focus Recipes v1.0 (500, CC BY 4.0) as seed, re-calculated nutrition, localised; growth strategy per consultation. NutriCuisine rejected (third-party recipe content, research-only wording).
- N5 Recipe import: Schema.org Recipe JSON-LD + local ingredient parser + database matching; personal-only unless the user owns the recipe.
- N6 Local recommendations (no AI): constraint-based ranking against remaining targets, preferences, exclusions/allergens (hard constraints; unknown allergen ≠ safe), time, equipment, cost tier, variety, training day; portion scaling.
- N7 Adaptive targets: trend-weight energy-balance expenditure estimate, weekly check-in, no workout-calorie add-back, no double counting across wearables, safety floors (Q: autonomy, safety).
- N8 Meal planning, pantry, shopping list (Q: depth).
- N9 Unified coach (fitness + nutrition + recovery), compact context summaries, safety handling for medical/ED-sensitive cases.
- N10 Unified onboarding (short; strict requirements vs preferences), combined strategy.
- N11 Reports: existing post-workout / Friday / Monday reports gain nutrition; optional end-of-day summary; deterministic stats, AI for interpretation.
- N12 Watch: water, one-tap usual meals, today's calories/protein tile, optional reminders; workout controller stays the priority.
- N13 Health Connect nutrition + hydration write (and read where useful).

**Personal content, forking, contributions, releases**
- C1 Personal library: My Workouts / Exercises / Programmes / Foods / Meals / Recipes / Meal plans.
- C2 "Make it mine" (fork): independent copy with source id + version, attribution, never overwritten by official updates; optional "original was updated — see changes".
- C3 Create from scratch with duplicate check first; personal content usable immediately.
- C4 Contributions (Q: flow, visibility, rewards): consented submission of reusable templates only (no history, diary, body data); licence grant; duplicate grouping.
- C5 Admin review: queue, duplicate clustering, fork-vs-original diff, nutrition/ingredient verification, licence checks, translations, request changes, approve/reject/merge, demand ranking.
- C6 Release management: pending → review → approved → staged for release → published / rejected / archived; versioned, signed content packages delivered separately from app binaries; validation, compatibility, rollback; personal content untouched.
- C7 One shared content model (official / licensed / imported / personal / fork / AI-assisted / submission) with type-specific payloads.

**Commercial & platform additions**
- P1 Usage system ordinary users understand (allowance bar, "about N meal photos left", at-cost credit packs), no auto overage.
- P2 Cost benchmarks: light / typical / heavy / extreme user scenarios across fitness + nutrition AI, admin dashboard integration.
- P3 Financial console: revenue, store proceeds, AI spend by pillar/provider, contribution profit, free/BYOK/managed cohorts, promotions, refunds, infra, projections, risks; reconciliation of provider usage and verified store transactions.
- P4 Gateway safeguards: server-side ledger, cost reservation before each request, per-user and global caps, provider-side hard limits (OpenAI project hard limit), idempotent purchase handling.
- P5 Myoza Connect / structured imports extended to nutrition and personal content (scoped, no admin or raw personal-data exposure). Note: the earlier "remove Connect" request removed the old MCP server; Connect returns as scoped structured import.
- P6 Navigation/design rethink for one coherent product (AMOLED black + orange default, themes, animations, 9 languages, accessibility kept).
- P7 Store compliance for the expanded scope (health/nutrition claims, UGC rules only if content becomes user-to-user, subscriptions, consumables, account deletion).

**Physical testing (owner participation)**
- T1 Home session (scripted, ~20–30 min): owner says when. T2 Gym session afterwards. Development continues meanwhile; simulated sensor tests are never reported as real-world accuracy.

## Acceptance journeys (to be tested end-to-end)
Free user gets useful meal recommendations without managed AI · photo meal → correct → log · recipe import → calculated nutrition · new meal created and saved · fork recipe → edit → recalculated · fork workout → change → complete · submit recipe/workout → owner reviews → staged → released · official update keeps personal versions · unified fitness + nutrition assessment · allowance exhausted → buy credits / BYOK / wait · lapsed subscriber keeps all records · gateway refuses a request that would exceed caps · duplicate purchase event → no duplicate credits · disconnected watch keeps completed sets · website + contributions secure on dev infrastructure.

## Queued improvements from real-device checks (2026-12-02)
- R-HC1 Derive resting heart rate (and a nightly HR trend) from raw Health Connect heart-rate samples when the source app (Samsung Health) does not write RestingHeartRate/HRV records; readiness must stay meaningful with sleep-only data.
- R-AUTH1 Help text for Google sign-in when an email/password account with the same address exists (Firebase replaces an unverified password provider).
