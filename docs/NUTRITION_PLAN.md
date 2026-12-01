# Myoza Nutrition & Ecosystem — research and proposed design

Status: consultation (2026-12-01). Nothing here is implemented. Decisions marked **(owner)** come from the consultation; everything else is my default, which the owner may override.

## 1. What makes people quit food tracking (and Myoza's answer)

Review analyses of MyFitnessPal, Yazio, Lifesum, Cronometer and MacroFactor in 2026 point to the same friction: ads and video interruptions during logging, basic features paywalled (MFP moved barcode scanning behind premium), unreliable user-submitted entries, missing regional foods, and AI photo features that guess badly. MacroFactor is praised for its adaptive expenditure algorithm and verified database but has no free tier.

Myoza's answer:
- No ads, ever. Barcode, search, recipes, local recommendations and adaptive targets are free.
- Verified data first. Generic foods come from government tables. Packaged foods come from Open Food Facts, flagged by completeness. User corrections stay personal until reviewed.
- Logging that takes seconds. Meals are predicted by time of day and habit ("your usual breakfast", one tap). The app remembers portions, can repeat yesterday, lets you build saved meals from what you just logged, offers quick-add, and parses natural language locally.
- AI photos never invent nutrition. AI names the components and estimates portions; Myoza matches them to database records and does the arithmetic. Hidden fats and sauces are prompted for explicitly ("cooked with oil? ~1 tbsp"). Results show ranges, not false precision.

## 2. Food data sources (licence check)

| Source | Use | Licence / limits | Verdict |
|---|---|---|---|
| USDA FoodData Central (Foundation, SR Legacy, FNDDS) | generic and whole foods, raw/cooked | public domain (CC0) | **Core bundled set**, a few MB compact |
| ANSES Ciqual (FR, ~3,000 foods) | European generic foods | Etalab Licence Ouverte (commercial OK with attribution). Site was down during the check, so re-verify | Bundle if confirmed |
| UK CoFID (McCance & Widdowson) | UK foods | dataset under OGL (commercial OK); FN-NBRI's API/tools are CC BY-NC-SA | Use the downloadable dataset, not their API |
| CREA / BDA (Italy) | Italian generic foods | no open licence found | Do not use without written permission (owner could ask CREA) |
| Open Food Facts | packaged products, barcodes, allergens, labels | data ODbL (attribution + share-alike for derived *databases*); images CC BY-SA; API about 15 product reads/min per user IP, custom User-Agent required | Barcode lookup on demand from the device, cached locally; optional country packs from the dumps. Kept as a **separate database layer** so share-alike does not reach Myoza's own data |

Architecture: a bundled core (USDA plus EU generic foods, multilingual names, ~10–20 MB) plus a lazy barcode cache, optional regional packs, and in the future a Cloudflare-cached mirror/search for scale. Per-nutrient "missing" is stored separately from 0. Every value keeps its source and method. Phone package target stays ≤128 MB.

## 3. Recipes

- **Focus Recipes v1.0** exists (Nov 2026): 500 fitness recipes, CC BY 4.0 ("you can use, change and sell it"), one photo per dish, Spanish + English, per-serving macro estimates. The page footer also says "All rights reserved"; the dataset licence applies to the dataset, but a confirmation email from the owner to Focus about the photos would remove doubt. Plan: use it as the seed, re-calculate nutrition from ingredients via the engine, localise into 9 languages, attribute.
- **NutriCuisine**: rejected. Its recipes come from BBC Good Food, Delish, Heart UK and similar sites, and the README says it is "cleared for research purposes". The repo's Apache licence doesn't grant rights to that content.
- **recipe-macros-scraper**: it has no licence, so its code won't be used. I'll reimplement the idea independently: Schema.org Recipe JSON-LD, then a local ingredient parser, then database matching, then unit/density conversion, then per-serving nutrition.
- Imported web recipes stay **personal**; they can only be submitted if the user wrote them.

## 4. Engine and recommendations (no AI needed)

- Nutrition engine: deterministic, per ingredient, using cooked/raw yields, densities and edible portions. Scaling 100 g → 150 g of pasta recomputes instantly. Uncertainty propagates (photo estimates, incomplete products).
- Recommender: hard filters (allergens; unknown allergen data counts as "not verified safe"; exclusions; diet), then scoring (fit to remaining kcal/protein after portion scaling, preference learned from logs/favourites/skips, variety penalty, time, equipment, cost tier, training day, meal type), then portion solver. Example: "650 kcal / 35 g protein left" gives 5 dinners scaled to fit. All on-device.
- Weekly planner: the same scorer plus a small optimisation over the week (variety, leftovers, shared ingredients to cut shopping).

## 5. Targets and fitness integration

- Expenditure is estimated from a trend weight (smoothed weigh-ins) and logged intake (energy balance), updated weekly. Workout calories are **not** added back, and wearable calories are not summed across devices; they only inform the starting estimate and the display.
- Training-day awareness (Mon/Thu upper, Tue/Fri lower): carbs and timing suggestions around sessions. Protein is targeted from body weight and goal. The karting weight limit (<85 kg) feeds the goal guardrails.
- Plateau logic uses the trend, not daily noise. The coach can flag an unsustainable combination (deep deficit + rising training load + falling performance).
- Safety: calorie floors, maximum rate of loss, no deficit coaching for minors, an eating-disorder-sensitive mode (numbers hidden), and medical conditions referred to professionals (the coach is not a clinician).

## 6. AI cost sketch (to be benchmarked; current price table)

One meal-photo recognition ≈ 2.5k input + 0.6k output tokens:
- cheap tier (gpt-6-luna-class): ≈ $0.0006
- mid tier (gpt-6.2-sol-class): ≈ $0.011

At 3 photo logs a day (~90/month), that is $0.05 (cheap) to $1.00 (mid), so photo logging is affordable within the ~€2.03 allowance if routing is smart. Quality per tier is the open question; benchmarks with real meal photos will decide. Text logging, search, recipes, recommendations and plans run locally at zero AI cost.

## 7. Content ecosystem

- One content model (official, licensed, imported, personal, fork, AI-assisted, submission) with type-specific payloads (exercise, workout, programme, food, meal, recipe, meal plan). Each item carries a source id + version, attribution, licence and visibility.
- "Make it mine" creates an independent copy. Official updates never overwrite it; the user may see "the original changed — view / apply changes".
- Contributions send only the reusable template, never history, diary, body data or goals. The user grants Myoza a licence. Duplicates are clustered locally and server-side.
- Official content ships as signed, versioned content packages (catalogue data plus media) that the app downloads, validates and can roll back, independent of APK releases. This is allowed by both stores because it is content, not executable code. The owner decides when to publish.
- Because user content only becomes public after owner approval (no user-to-user sharing), the stores' heavier UGC obligations (report/block, 24-hour moderation) don't apply in v1.

## 8. Infrastructure

- Cloudflare free: Pages (website + admin UI), Workers (AI gateway, contributions API, content packages, store-receipt verification), D1 (ledger, submissions, releases). R2 is avoided at first because its activation may ask for a payment method; content packages are served from Pages/Workers static assets. Admin login uses Firebase/Google sign-in plus an owner allowlist and audit log in D1.
- Provider safety: dedicated OpenAI project with a **hard** monthly spend limit (enforced, returns 429 `project_spend_limit_exceeded`), plus the gateway's own per-request cost reservation and global cap. Gemini/Anthropic only get budget alerts plus quotas, so the gateway cap is what actually stops spend.
- A local dev stack (wrangler + Miniflare + Firebase emulator) mirrors everything.

## Sources
- Open Food Facts API & licence: https://openfoodfacts.github.io/openfoodfacts-server/api/ · https://openfoodfacts.github.io/openfoodfacts-server/api/tutorials/license-be-on-the-legal-side · https://wiki.openfoodfacts.org/ODBL_License
- Focus Recipes dataset: https://focusathletics.app/en/recipes/dataset
- NutriCuisine: https://github.com/NutriCuisine/database
- CoFID: https://www.gov.uk/government/publications/composition-of-foods-integrated-dataset-cofid · https://fnnbri.quadram.ac.uk/?p=34
- Etalab Licence Ouverte 2.0: https://www.data.gouv.fr/pages/legal/licences/etalab-2.0
- BDA Italy: https://bda.ieo.it/
- App complaints: https://nutrola.app/en/blog/we-analyzed-50000-calorie-tracker-reviews-what-users-actually-complain-about-2026 · https://www.mynetdiary.com/diet-app-scorecard-june-2026.html
- MacroFactor expenditure: https://macrofactor.com/macrofactors-algorithms-and-core-philosophy/ · https://help.macrofactorapp.com/dashboard/weight_trend/
- OpenAI spend limits: https://developers.openai.com/api/docs/guides/spend-limits
- Cloudflare R2: https://developers.cloudflare.com/r2/pricing/
- Apple App Review Guidelines (1.2): https://developer.apple.com/app-store/review/guidelines/ · Google Play UGC: https://support.google.com/googleplay/android-developer/answer/9876937
