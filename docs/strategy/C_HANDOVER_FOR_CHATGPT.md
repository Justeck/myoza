=============================== COPY EVERYTHING BELOW THIS LINE INTO CHATGPT ===============================

Hello ChatGPT. This is a handover about **Myoza**, the fitness and nutrition app I (the owner) have been discussing
with you. It was written by the AI development agent (Claude, working in Claude Code on my PC) that has been
building Myoza. The agent inspected the actual repository, its documentation, its commit history and its test results
when writing this. It is current as of **2 December 2026, version 0.5.1 (build 9)**.

Please use it as the factual baseline for our product discussions. Where it says something is *not* done or *not*
verified, treat that as authoritative. Planned work is never described as finished here.

---------------------------------------------------------------------------------------------------------------
## 1. What Myoza is

**One sentence:** a training and nutrition coach for Android phones and Wear OS watches (iOS and Apple Watch
planned). It guides gym workouts set by set from the phone or the watch, tracks food, suggests recipes, adapts
nutrition targets, and has an AI coach that sees training, recovery and nutrition together.

**Intended users:** people who lift in a gym and care about progress and body composition, from beginners to
experienced lifters, worldwide (9 languages from day one: English, Italian, French, Spanish, German, Portuguese,
Russian, Simplified Chinese, Arabic with right-to-left layout).

**Design philosophy:**
- Local-first and offline-first: everything works without signal; the cloud is backup and sync only.
- Premium look: AMOLED black with orange as the default; 6 themes (ember, crimson, glacier, graphite, sandstone,
  volt).
- Calm and uncluttered: optional modules stay hidden until switched on.
- Honest: estimates are labelled as estimates; a missing nutrient is never shown as zero.
- No location tracking anywhere.

**History:** the project began as "RepMax", a strength-only AI coach with bring-your-own-key AI. It was renamed
**Myoza** on 1 Dec 2026 (Android package `app.myoza`). The scope grew to nutrition, recipes, supplements, personal
content and managed AI. On 2 Dec 2026 the old name was removed everywhere: GitHub repository, Firebase project,
signing certificate, git history and local folders.

## 2. Commercial model (agreed decisions)

- **Free forever:** everything that runs economically on the device. That covers workout tracking, exercise guides,
  the watch app, programme creation, local progression, food tracking, recipes, local recommendations and analytics.
  Cancelling a subscription never locks anyone out of their own records.
- **BYOK (bring your own key), free:** users can paste their own OpenAI, Anthropic (Claude) or Google Gemini key, with
  Economy and Max quality tiers. It is a secondary but clearly accessible path, with no Myoza pricing shown on it.
- **Managed AI, "Myoza AI", €3.99/month** through Google Play / App Store billing only:
  - Includes a monthly AI allowance (currently €2.03 of AI cost), sized so each regular subscriber leaves at least
    €0.50 contribution profit after VAT, store commission, AI cost and operating cost.
  - All parameters are configurable in the owner console.
  - An allowance announced for a paid period is never reduced mid-period.
- **When the allowance runs out:**
  - Buy credit packs (store consumables) priced at cost (no markup), switch to BYOK, wait for renewal, or keep using
    the free features.
  - **No automatic overage charges.**
  - The app shows the allowance in plain language ("about N meal photos left").
- **Payments:** native store billing only. No Stripe, no web payments.
- **Promotions:** configurable (intro offers, trials such as 2 months for 1, promo credits); the financial impact is
  calculated before activation.
- **Hosting:** Cloudflare free plan. Measured typical AI cost is about **€0.60 per active user per month**
  (`docs/AI_COSTS.md`).
- **Not yet registered:** Google Play Console, Apple Developer Program, business registration (partita IVA). The
  owner decides when; nothing is spent without his approval.

## 3. Architecture and technology

- **Repository:** private GitHub `Justeck/myoza` (55 commits after a history rewrite on 2 Dec 2026). Local folder
  `C:\Users\justi\Projects\Myoza`.
- **Android:** Kotlin 2.4, Jetpack Compose (Material 3), Room 2.8 (versioned schemas, automatic migrations, migration
  tests), WorkManager, Health Connect, ML Kit (on-device barcode and text recognition), CameraX, Firebase Auth +
  Firestore (backup only).
- **SDK levels:** phone minSdk 30 (Android 11), target/compile SDK 37; watch minSdk 33.
- **Modules:**

  | Module | Lines of Kotlin | Contents |
  |---|---|---|
  | `core:domain` | 3,898 | Pure Kotlin, no Android: session event engine, progression, readiness, nutrition engine, week planner, recipe model, cycle tracker, compatibility layer, programme validator/generator, model routing rules |
  | `core:data` | 1,046 | Room database, key-value store, backup |
  | `core:sync` | 341 | Phone↔watch protocol (Wear Data Layer) |
  | `core:designsystem` | 933 | Themes, palette, exercise figure rig |
  | `app` (phone) | 14,613 | — |
  | `wear` (watch) | 1,006 | — |

- **Workout engine:**
  - Event-sourced with Lamport ordering: every action (start, set, rest, edit, skip) is an event; the state is a
    replay.
  - Phone and watch exchange events, so a workout can start on one device and continue or end on the other.
  - The watch logs offline and merges into identical event logs.
  - Measured sync latency in release builds is about 2.2–2.5 s.
- **Backend:**
  - Cloudflare Worker `myoza-api` at api.myoza.app (TypeScript) with a D1 SQLite database, a cron job every 30
    minutes, and Firebase ID-token authentication.
  - Endpoints:
    - managed AI gateway (`/v1/ai/respond`), with every request reserved and settled in a server-side ledger;
    - billing verification;
    - allowance (`/v1/me`), promotions;
    - contributions and AI triage;
    - private share links;
    - account deletion;
    - official content releases;
    - version handshake (`/v1/config`; `426 update_required` for unsupported builds);
    - owner admin API.
  - Caps per minute, per user per day and globally per day.
- **Websites (Cloudflare Pages):**
  - myoza.app: home, privacy, terms, credits, delete-account, share-link landing page.
  - admin.myoza.app: owner console (submissions, releases, pricing, promotions, costs, audit, feedback, triage);
    it has no access to users' health data.
  - content.myoza.app: recipe packs.
- **Firebase:** project `myoza-app` (Spark free plan, Firestore in the EU, Email/Password sign-in). Google sign-in is
  coded but hidden until the owner approves enabling the provider.
- **AI routing:**
  - Three slots: cheap / balanced / top.
  - With OpenAI that is gpt-6-luna / gpt-6.2-sol / gpt-6.2-astra; with Claude, Haiku 5.5 / Sonnet 5.5 / Fable 5.2;
    with Gemini 4, Hydrogen / Neon / Carbon.
  - New model generations are picked up automatically from each provider's model list.
  - Coach chat starts on the cheap model and escalates only for questions needing judgement.
  - Managed AI currently uses a capped development OpenAI project.
- **Compatibility layer (0.5.1, `docs/COMPATIBILITY.md`):**
  - Formats only grow.
  - Older app versions read newer data leniently and keep unknown fields when they write back.
  - They never overwrite a cloud backup from a newer version.
  - Phone and watch exchange version info; the server can ask outdated apps to update.
  - Test fixtures are saved per release.

## 4. What exists, and how sure we are

Labels used below:
- **[VERIFIED]:** exercised on the real Samsung Galaxy S24 Ultra + Galaxy Watch Ultra, or on live infrastructure.
- **[EMULATOR]:** verified on emulators only.
- **[TESTED-CODE]:** covered by automated tests, but not exercised end to end on a device.
- **[PARTIAL]:** partly built.
- **[MOCK]:** simulated.
- **[PLANNED]:** not built.
- **[BLOCKED]:** waiting on an external dependency.
- **[OWNER]:** waiting for the owner.

**Training**
- RepDB exercise catalogue: 708 exercises with bundled images (start/peak poses), texts in 9 languages, search,
  filters, variations. **[VERIFIED]**
- Custom exercises (marked "unverified"); "Make it mine" copies of exercises keep the original's illustration.
  **[VERIFIED]**
- Programmes:
  - Built-in templates and a programme validator/generator. **[TESTED-CODE]**
  - Gym-plan import (paste or photo) with AI critique, improvement and chat. **[EMULATOR]**
  - Programme versions with restore. **[EMULATOR]**
- Guided workout on the phone: prepare, weigh-in, warm-up, sets, confirm reps + difficulty, rest timer, "machine
  busy", extra sets, skip/postpone, cooldown, sauna, Discreet Set Mode (black screen). **[EMULATOR]**; core flows
  **[VERIFIED]**.
- Progression: deterministic double progression, readiness estimate, warm-up generation. **[TESTED-CODE]**
- Watch app (Wear OS): today's workout, start, sets with heart rate and rep estimate, weight editor on the rotating
  bezel, rest ring + haptics, exercise queue, actions (busy, later, skip, add set, pause, end), tile, ongoing
  activity, offline logging. **[EMULATOR]**
  - Phone↔watch start / begin / discard sync **[VERIFIED]**.
  - Real heart-rate quality, accelerometer rep accuracy and haptics during a real session: **not yet verified**
    **[OWNER: home and gym sessions pending]**.
- Machine profiles with seat/pad settings; machine photo scan with AI + web search. **[EMULATOR]**
- Progress: body weight, measurements, progress photos (on-device alignment, never uploaded), weight-goal modes
  (karting, fight, rowing…). **[EMULATOR]**

**Nutrition**
- Food database:
  - 16,084 generic foods (USDA FoodData Central + UK CoFID), named in 9 languages, with search and portions.
    **[VERIFIED]**
  - Barcodes via Open Food Facts; label text recognition on the phone. **[VERIFIED]**
- Diary:
  - Meals, water, usual items, copy meals, saved meals with one-tap logging. **[VERIFIED]**
  - Meal photo (AI recognition → database match → deterministic nutrition; user corrects before saving).
    **[VERIFIED]** (1 test photo)
- Targets:
  - Formula start, training-day cycling, optional "no numbers" mode. **[VERIFIED]**
  - Weekly adaptive check-in with explanation and undo. **[TESTED-CODE]** (needs a real week of data)
- Recipes:
  - 1,861 recipes in 7 downloadable regional packs (Focus Recipes v1.0, CC BY 4.0, adapted, plus Myoza
    originals generated with AI; nutrition always recomputed by Myoza's own engine). Packs work offline.
    **[VERIFIED]**
  - A daily pipeline adds more within the cost cap **[running]**.
- Local "what should I eat" suggestions (no AI); week plan + shopping list; recipe editor; import from a recipe link
  (schema.org). **[VERIFIED]**
- Health Connect: writes nutrition and hydration; reads sleep, HRV, resting heart rate, steps, SpO₂, weight and
  body fat. Write and read paths are verified with simulated data; Samsung Health data over several days on the S24
  is **not yet verified**.
- Supplements and medications:
  - Supplements: evidence-graded catalogue, personal schedule, reminders, watch quick-log.
  - Medications: private, user-set reminders only, never shared. The coach adapts expectations but never gives
    doses, cycles or sources. **[EMULATOR/VERIFIED partly]**
- Optional modules (off by default): alcohol & caffeine, fasting window, eating-out helper, **cycle tracking**.
  - Cycle tracking:
    - start/end with undo, edit/delete, month calendar with estimates;
    - day log (flow, 14 symptoms, energy, note), averages and regularity, phase tips;
    - reminder with a generic lock-screen text, coach access switch;
    - **import from Samsung Health / Health Connect** (read-only; own entries win).
  - Cycle UI is **[VERIFIED]**. The Health Connect cycle import is verified with simulated data on the emulator;
    importing the owner's real data is **[OWNER]**.
- Watch food page: calories and protein, +250 ml water, usual items, supplements due. **[VERIFIED]**

**Coach and AI**
- AI coach chat, post-workout / Friday / Monday reports, morning brief, exercise Q&A; it sees training, recovery,
  nutrition, supplements and logged medications. **[VERIFIED]** (managed gateway + BYOK in debug builds)
- Offline queue: AI requests made offline complete later. **[EMULATOR]**
- Managed AI:
  - Gateway, ledger, caps and owner console are real (dev OpenAI project). **[VERIFIED]**
  - Store purchases: **sandbox only** **[MOCK]**. Real Play / App Store verification returns "not configured"
    until store accounts exist **[BLOCKED/OWNER]**.

**Personal content and community**
- My library, "Make it mine" (copies keep their source, are never overwritten by official updates), start a saved
  workout, use a saved programme. **[VERIFIED]**
- Private share links (90 days, revocable; no public browsing). **[VERIFIED]**
- Contributions: templates only (never history, diary or body data), sent by default with disclosure, global switch
  and per-item opt-out. AI triage on the server; the owner approves releases. **[VERIFIED]**
- Official content releases (signed, versioned, rollback-aware): backend **[TESTED-CODE]**; app sync not exercised
  with a real published release.
- Myoza Connect: import/export `.myoza` files (programmes, workouts, recipes, foods). **[VERIFIED]**

**Accounts and data**
- Email sign-up/sign-in, one database per account, two-way Firestore backup with restore on a new phone, account
  deletion (Firebase + backup + Myoza server records). **[VERIFIED]**
- Backups from before the rename restore again (fixed 2 Dec 2026). **[VERIFIED]**
- Data never lost on updates: Room migrations with tests; backup format "only grows". **[TESTED-CODE]**

**Platforms**
- Android phone + Wear OS: built. **[VERIFIED]** on S24 Ultra (Android 17) + Galaxy Watch Ultra.
- iOS / Apple Watch / other wearables: **[PLANNED]**. A full assessment exists (see section 8). No iOS code exists
  yet. The core logic module is pure Kotlin and portable.

## 5. Testing and quality (evidence)

- **Automated:** 86 JVM unit tests (domain 82 incl. compatibility fixtures and 15 cycle tests; watch protocol 4), all
  passing. 4 instrumented data-layer tests and 1 emulator-only Health Connect import test, passing. 57 API checks
  against the local Worker, all passing, including payments, caps, contributions, share links, deletion and the
  version handshake.
- **CI:** GitHub Actions "Test & build", green on the latest commits.
- **Devices:** Samsung Galaxy S24 Ultra (SM-S928B) and Galaxy Watch Ultra (SM-L715F), both Android 17, over wireless
  ADB. Emulators: Pixel-class phone API 37 and Wear OS XL Round API 37 (paired).
- **App size:** phone release APK **67.6 MB** (arm64; the food database is about 38 MB of it), watch **4.3 MB**.
  The budget is ≤128 MB.
- **Known gaps and debt:**
  - Real sensor accuracy (heart rate, reps) is unverified.
  - The weekly adaptive targets need real weeks of data.
  - Machine translations in 8 languages are not yet reviewed by humans.
  - The privacy policy and terms are drafts that need legal review.
  - The production Worker still runs with `ENVIRONMENT=development` (sandbox purchases allowed) and a D1 database
    named `myoza-dev`. Both must change before launch.
  - No crash reporting or analytics SDK (deliberate for privacy; a privacy-safe crash reporter is still to decide).
  - Some Chinese Android skins may kill background reminders (untested).
  - The phone `app` module is large and will be split during the multiplatform work.
  - A temporary QA test account in Firebase is to be deleted after testing.
- **Licences:**
  - RepDB exercise data: in-app only, no redistribution, no generative AI on its images, attribution required.
  - Open Food Facts: ODbL (kept as a separate layer).
  - USDA: public domain. CoFID: Open Government Licence.
  - Focus Recipes: CC BY 4.0 (attribution on a Credits screen).
  - Copying copyrighted recipe sites was declined twice on legal grounds.
- **Security:**
  - API keys never in the app or the repository; managed-AI keys only in Worker secrets.
  - Client-side payment signals are never trusted.
  - Health data never leaves the device except in the user's own backup.
  - The owner console has no access to health data.

## 6. Decisions that replaced earlier ones

- RepMax → Myoza; strength-only → training + nutrition + recovery.
- BYOK as the main path → managed AI as the default, BYOK secondary.
- The MCP bridge was removed (owner's request). "Myoza Connect" returned as scoped file import/export.
- Recipes: no bundled recipes; downloadable regional packs instead; target thousands at launch.
- No pantry tracking (shopping list from plans only).
- No public social feed (private links only).
- No steroid database (custom private logging only).
- No GPS or location tracking.
- No web payments.
- No auto-publishing of AI-generated exercises.
- Firebase project recreated as `myoza-app` (accounts migrated with the same user IDs and passwords).
- New release signing key `CN=Myoza` (the app is not yet published, so this was safe).

## 7. Outstanding work and blockers

**Owner actions:**
- OK to enable Google sign-in (free).
- An inbox for privacy@ and support@myoza.app.
- When to register for Google Play / Apple developer programmes.
- Business registration.
- Lawyer review of the policies.
- The home and gym watch test sessions.
- Allowing the Health Connect cycle import on his own account.

**Backlog themes still open (from `docs/BACKLOG.md`):**
- physical test campaign;
- store readiness (data safety, Health Connect declaration, subscriptions);
- financial console depth (revenue reconciliation once stores exist);
- navigation/design consolidation for the expanded scope;
- local-first AI benchmarks;
- Apple / Google sign-in;
- remaining acceptance journeys;
- Ciqual (French food table) import (server was down).

**Blocker register (`docs/BLOCKERS.md`):**
- B2/B12: physical sensor sessions.
- B3: Samsung-exclusive metrics need Samsung partner approval.
- B6: real store billing.
- B7: Google sign-in.
- B8: verified app links need the store signing key.
- B9: Ciqual.
- B10: email routing.

## 8. The cross-platform and research proposal now under discussion (not started)

The owner asked the agent to assess a large competitor-research programme (about 60 apps plus open-source projects)
and full cross-platform support. The agent's recommendations, pending the owner's approval:

**Architecture:**
- Kotlin Multiplatform for shared logic.
- Compose Multiplatform for the iOS phone UI.
- Native Swift/SwiftUI for the Apple Watch app and iOS-specific integrations (HealthKit, StoreKit 2, Sign in with
  Apple).
- A shared health/wearable abstraction layer (capabilities, data sources and provenance, de-duplication).

**Wearables:**
- **Full workout control:** Wear OS (Samsung, Pixel, Xiaomi Watch 2/5, others; already built) and Apple Watch (to
  build).
- **Limited native app:** Garmin through Connect IQ.
- **Data through Health Connect (Android) and HealthKit (iOS):** Fitbit, Xiaomi bands, Oura, WHOOP, Polar, Withings
  and others.
- **Universal live heart rate:** standard Bluetooth heart-rate straps.

**Notable 2026 facts:**
- The Fitbit Web API was switched off on 2 Nov 2026 (the Google Health API replaces it).
- Samsung Health Data SDK distribution needs partner approval.
- Garmin Health API access is approval-based (new requests reported paused).
- The Strava and Oura API terms restrict AI use of their data, so Myoza's coach must not consume them.

**Sequence:**
- **Now, no cost:** multiplatform refactor of the shared core, health abstraction + Bluetooth heart rate, and
  research of free and open-source apps.
- **Next:** iOS app, then Apple Watch (needs a Mac, an iPhone, an Apple Watch and the $99/year Apple programme).
- **Then:** Garmin.
- **Last:** vendor cloud APIs, only where needed.

**Research method:**
- A research emulator with a separate Google account; one premium trial at a time.
- Evidence labels: Observed / Documented / Inferred / Unknown.
- Findings go into `docs/research/` and become backlog proposals only after an integration gate (value, fit,
  local-first, AI cost, size, portability, maintenance) and owner approval.
- GPL/AGPL projects are studied only, never copied.

## 9. The agent's assessment

- Android + Wear OS: a broad, working beta-quality product. Its core loops are verified on real devices.
- **Before a public Android launch:**
  - the real-world sensor sessions;
  - store accounts and real billing verification;
  - production configuration (environment flag, database naming, new production AI key and limits);
  - human-reviewed translations;
  - legal review of the privacy policy and terms;
  - a crash-reporting decision.
- iOS and other wearables have not started. They are best done after the shared-core refactor.
- The biggest risk is scope: adding many competitor features would delay launch and bloat the app. The agent
  recommends launching Android with the existing scope polished, and running research in parallel to rank
  improvements.

**How to help:** please challenge the product strategy, prioritisation and commercial assumptions, but treat
implementation facts and statuses above as ground truth. Where something conflicts with what you remember, the
statement above wins (it reflects the repository on 2 Dec 2026). Don't assume API keys, passwords or personal health
data are available. None are included here.

=============================== END OF HANDOVER ===============================
