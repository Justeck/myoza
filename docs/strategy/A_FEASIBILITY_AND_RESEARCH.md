# A — Feasibility assessment and recommended research strategy

_Prepared 2 Dec 2026 for the owner's consultation "Pre-development consultation, competitor research, cross-platform
compatibility and project status". Nothing here has been implemented; implementation waits for explicit approval._

## 1. Verdict

**Yes, most of this is feasible, but not all of it, not all at once, and not all on this PC.**

| Part | Feasible? | Why |
|---|---|---|
| Android competitor research (emulator, plus the S24 only where hardware is needed) | **Yes** | I already drive the S24, the Watch Ultra and both emulators through ADB: screenshots, UI-tree dumps, taps, text entry and logs. Research is the same work at larger scale. |
| Wear OS competitor apps and phone↔watch behaviour | **Yes, partly** | The Wear emulator has Play Store. Real sensor behaviour (heart rate, reps) needs the Watch Ultra. |
| Open-source repositories, documentation, papers, public reviews | **Yes** | Read and analyse directly. Licences are checked before any reuse. |
| Persistent research database and feature matrix | **Yes** | Plain files in the repo (`docs/research/`), the same way the backlog, status and blocker register already survive long sessions. |
| Understanding proprietary algorithms | **Partly** | Behaviour can be measured with controlled synthetic inputs. Server-side logic, and anything that needs weeks of real data, can only be inferred. |
| Unattended trial-by-trial research | **Partly** | I can work long stretches alone, but sign-ins, starting trials (payment), cancelling them, CAPTCHAs, 2-step verification and any device that falls asleep need you. Each premium app needs about 2–4 short interventions. |
| iOS app and Apple Watch app | **Code yes; build and test not on this PC** | iOS and watchOS builds need macOS with Xcode. I can prepare the shared code and the architecture now. Building, simulating and on-device testing need a Mac (or cloud macOS) plus an iPhone and Apple Watch. |
| Garmin, Fitbit, Xiaomi, Huawei, Oura, WHOOP and others | **Varies widely** | See deliverable B. Several now need partner approval, a few forbid AI use of their data, and the Fitbit Web API was switched off on 2 Nov 2026. |

**The main challenge to your plan:** researching 60+ apps in depth before building would delay Myoza by months. Most of
these apps answer the same few questions. I recommend about 15 deep studies, 20 focused studies and brief checks for
the rest (§6). Research and the existing backlog then run side by side, not one after the other.

## 2. Answers to your 21 questions

1. **Navigating apps on emulators and physical Android devices.** Yes, demonstrated throughout this project with ADB
   screenshots, UI Automator dumps, taps and swipes, and `scrcpy` for live viewing. Limits:
   - It is slow, roughly 5–15 seconds per action including a screenshot.
   - UI Automator dumps are sometimes stale (seen on the S24), so I fall back to screenshots.
   - Apps using `FLAG_SECURE` show black screenshots. Few fitness apps do, but some medication apps may.
2. **Whether these tools are thorough enough.** Yes, for screens, flows, settings, free versus premium, exports and
   error handling. Animation and motion quality is judged from short screen recordings (`adb screenrecord`), which is
   adequate but not the same as holding the phone.
3. **Wear OS apps and phone↔watch interactions.** Yes. The paired emulators cover install, pairing, UI and sync. The
   Watch Ultra covers real sensors, haptics, battery and the hardware buttons. The watch's Wi-Fi debugging drops when it
   dozes; the "stay awake on any charger" fix from today mostly solves this.
4. **Features that need physical hardware.**
   - Camera food photos and barcodes (the emulator can be fed images; real lighting needs the phone).
   - Rep counting and sensors.
   - Heart-rate straps (Bluetooth) and watch haptics.
   - Health Connect with real Samsung Health data.
   - Apps that check device integrity or refuse emulators: some banking-grade apps, rare in fitness.
   - Anything iPhone or Apple Watch.
5. **Whether APK files help.** Only a little. A manifest shows permissions, SDKs and watch support, which is useful and
   legitimate. Decompiling proprietary apps to extract algorithms or assets would likely breach their terms and risk
   copyright claims, so I won't do it. Installing from Play on the emulator is enough.
6. **Testing complex behaviour (progression, nutrition).** Yes, with scripted synthetic profiles: set histories with
   controlled difficulty ratings, food diaries and weight trends. Limits:
   - Many adaptive features update weekly and need 2–4 weeks of history.
   - Trials last 7–14 days. I backfill past dates where an app allows it and change the emulator date where the app
     uses device time.
   - Server-side logic cannot be fast-forwarded. Those findings are labelled "inferred".
7. **How much proprietary behaviour can be understood.** Their inputs, outputs and rules of thumb, often well enough
   to build something equivalent or better. Their exact formulas and models, rarely. Some publish their methods (for
   example MacroFactor's expenditure approach and RP's hypertrophy rules), and documented material is labelled as such.
   Every finding carries an evidence label (§4).
8. **Downloading and integrating open-source repositories.** Yes, with an important licence gate:
   - Several of the listed projects are GPL or AGPL (for example wger, Mealie, Tandoor, KitchenOwl, openScale, Loop
     Habit Tracker, OpenNutriTracker). Their code cannot go into closed-source Myoza; they are studied for ideas only.
   - Permissive ones (MIT, Apache, BSD), such as recipe-scrapers, ingredient-parser, OR-Tools, Horologist, ZXing,
     MediaPipe, ONNX Runtime and the Nordic BLE library, can be used with attribution.
   - Each licence is verified per repository before use (§9).
9. **A persistent research database across long sessions.** Yes. Files in `docs/research/` (one per app or repo, plus
   the matrices) survive context compression and interruptions, like `BACKLOG.md` does today.
10. **Working through trials without continuous supervision.** Mostly. Per premium app, you would need to:
    - start the trial (payment confirmation is yours);
    - possibly sign in once;
    - cancel before renewal. I keep a dated "cancel by" list and remind you, but I don't cancel subscriptions myself.

    Everything in between I can do alone, provided the PC and emulator stay on.
11. **What I need from you.** See §7.
12. **A complete iOS version alongside Android.** Not truly in parallel, and not on this PC. Writing the code is
    realistic: about 60–75% of the logic can be shared (deliverable B). But every iOS build, simulator run and
    on-device test needs macOS and Xcode, and quality depends on real-device testing. Recommended: sequential (shared
    core first, then iOS), not two apps at once at half quality each.
13. **A native Apple Watch app comparable to Wear OS.** Technically yes: watchOS supports full workout sessions,
    heart rate, motion and haptics. It is a separate SwiftUI app (Compose does not run on watchOS) that shares logic
    via Kotlin Multiplatform. It needs a Mac, an iPhone and an Apple Watch. This is about 4–6 weeks of focused work
    after the iOS app exists.
14. **Compatibility with Garmin, Fitbit, Xiaomi, Samsung, Pixel Watch and others.**
    - **Full:** Samsung Galaxy Watch, Pixel Watch, Xiaomi's Wear OS watches and other Wear OS devices (one codebase,
      already built), plus Apple Watch.
    - **Native but limited:** Garmin (Connect IQ app) and possibly Amazfit (Zepp OS mini app).
    - **Data only:** Fitbit trackers, Xiaomi bands and HyperOS watches, Oura, WHOOP, Polar, Suunto and COROS, reached
      through Health Connect and Apple Health, or through their own cloud APIs where they permit it.
15. **Which ecosystems can support full interactive workout controls.**
    - **Full:** Wear OS and watchOS.
    - **Good but limited:** Garmin Connect IQ. Workout controls and sensors are possible, but with a small screen
      toolkit, a separate language (Monkey C), limited memory and phone messaging through Garmin's own bridge.
    - **Possible:** Zepp OS (JavaScript mini apps).
    - **Not possible for third-party apps:** Fitbit, Xiaomi bands, Oura and WHOOP. Huawei HarmonyOS watches are
      technically possible but low priority outside China (unverified).
16. **Whether the architecture needs changes first.** Yes, and this is the most important near-term decision. Move the
    portable logic into Kotlin Multiplatform before building more Android-only code, and add a wearable/health
    abstraction (capabilities, sources, provenance, de-duplication) above Health Connect. The core module is already
    pure Kotlin (3,898 lines with only five Java-only imports), so this is a bounded refactor with no user-visible
    change and is fully testable now (deliverable B §2).
17. **Extra hardware, systems, tools, accounts or agreements.** Deliverable B §7. In short:
    - Mac (or cloud macOS), iPhone, Apple Watch.
    - Apple Developer Program ($99/year) once iOS is ready for TestFlight; Play Console ($25 once) when Android ships.
    - A Garmin watch only if Garmin is prioritised.
    - Optional partner applications (Samsung Health, Garmin Health API, Google Health API).
    - No other paid tools are needed.
18. **What is automated, what needs intervention, what can't be done.**
    - **Automated:** open-source and documentation research, free-tier app research, synthetic test scripts, matrices,
      Android and KMP development, Garmin and Zepp simulators.
    - **Occasional intervention:** trials, sign-ins, physical-device sessions, account approvals.
    - **Not possible here:** iOS/watchOS builds without macOS; proprietary server-side algorithms; long-term adaptive
      behaviour inside a 7-day trial; devices you don't own.
19. **What could stop parts of this.**
    - Platform restrictions: partner programmes, AI-use bans (Strava, Oura), the Fitbit shutdown.
    - Trial lengths shorter than adaptive cycles.
    - This PC's 16 GB of RAM: one phone emulator plus the watch emulator is the practical maximum.
    - Unattended runs stop when the PC sleeps or a sign-in appears.
    - Context limits in very long sessions, mitigated by the file-based research system.
    - Licences that rule out code reuse.
20. **Keeping Myoza from getting bloated.** Every research finding becomes a *candidate*, not a feature. It must pass
    the gate in §5:
    - user value and evidence;
    - fit with existing flows;
    - local-first;
    - AI cost;
    - size;
    - cross-platform reach;
    - maintenance cost.

    Accepted items go to the backlog as `R-` items **for your approval**. New features default to optional modules
    hidden until used, like cycle tracking today. Size and performance budgets stay enforced (app ≤128 MB, watch
    ≤10 MB).
21. **Not forgetting agreed requirements.** One source of truth stays: `docs/BACKLOG.md`.
    - Research adds; it never replaces.
    - The research system links each finding to backlog items.
    - The acceptance journeys and the blocker register keep governing "done".
    - Each phase in deliverable B lists which existing backlog items it must not regress.

## 3. Best research method per type of app

| Type | Best method | Notes |
|---|---|---|
| Android workout and nutrition apps (Hevy, Strong, MacroFactor, Cronometer…) | Play Store emulator with a dedicated research Google account; synthetic profiles; screen recordings | Keeps 60 apps and their health permissions off your personal S24. |
| Apps with a Wear OS companion (Hevy, Strong, Samsung Health…) | Paired phone and Wear emulators, then a short S24 + Watch Ultra check | Real haptics and sensors only on the physical pair. |
| Camera features (Cal AI, SnapCalorie, Foodvisor, barcodes) | Emulator fed with the same standard test photos for every app, then a real-camera spot check on the S24 | Gives a fair accuracy comparison across apps. |
| Health hubs (Samsung Health, Garmin Connect, Mi Fitness, Zepp, Health Sync) | Documentation plus the S24, where Samsung Health already exists; others from documentation and reviews unless you own the device | No device means documentation-level findings only. |
| iOS-only apps (Apple Health, Apple Fitness, iOS-only features) | Documentation, Apple's design resources, public videos; later an iPhone | Labelled "documented", not "observed". |
| Open-source projects (wger, Liftosaur, OpenNutriTracker, Mealie, MedTimer…) | Read code, tests and issues; run them locally where cheap (Docker or WSL is available) | Licence first. |
| Algorithms and science (progression, expenditure, recovery) | Papers, public methodology pages, then controlled black-box experiments | Evidence labels mandatory. |
| User sentiment | Play Store reviews (sampled, recent, 1–3★ and 5★), Reddit, forums | Summarised as themes, with no copying of review text. |

## 4. Evidence labels (every finding carries one)

- **O — Observed:** I saw it happen in the app, with a dated note and screenshot.
- **D — Documented:** the vendor or a paper says so (link kept).
- **I — Inferred:** reasoned from observed inputs and outputs (method written down).
- **U — Unknown:** not determinable with the available methods.

## 5. Research system and integration gate (proposed, to be built on approval)

```
docs/research/
  README.md               method, evidence labels, synthetic profiles, trial calendar ("cancel by" dates)
  apps/<app>.md           one template per app: journeys, free vs premium, platforms/wearables, strengths,
                          weaknesses, algorithms (O/D/I/U), user feedback themes, ideas for Myoza, licence/privacy,
                          testing notes, open questions, screenshots list (qa/research/<app>/, not committed)
  repos/<repo>.md         licence, architecture, reusable parts, quality, risks
  data/<source>.md        licence, coverage, update cadence, attribution
  FEATURE_MATRIX.md       feature × apps × Myoza (has it / better / worse / missing) + best reference + recommendation
  PLATFORM_MATRIX.md      ecosystems × integration levels (kept current; see deliverable B)
  LICENCES.md             every external resource with licence verdict (use / study only / avoid)
  CANDIDATES.md           gated proposals → owner approval → BACKLOG R-items
```

**Integration gate:** a candidate becomes a backlog proposal only if it scores well on:
- user value (with evidence);
- fit with existing flows (no parallel concepts);
- working locally / offline;
- AI cost per active user;
- size impact;
- cross-platform portability;
- maintenance and security risk;
- commercial differentiation.

Anything that only adds a screen without removing friction is rejected.

## 6. Recommended research order

Depth tiers: **Deep** is 1–3 days with synthetic profiles and journeys, **Focused** is 2–4 hours on specific
features, **Brief** is 30–60 minutes of documentation plus a first-run check.

**Wave 1: free and open, no trials needed (start immediately after approval)**
1. Liftosaur and wger (open-source workout logic, progression scripting): Deep, code-level.
2. Hevy (free tier, best-known logger, Wear OS and Apple Watch apps): Deep.
3. Strong (free tier, logger reference, watch apps): Focused.
4. Cronometer (free tier, micronutrients and data quality): Deep.
5. MyFitnessPal (free tier, market leader, database breadth and its well-known problems): Focused.
6. OpenNutriTracker, Waistline and Open Food Facts app (open source): Focused, code-level.
7. MedTimer and Loop Habit Tracker (open-source reminders and habit design): Focused.
8. Mealie, Tandoor and recipe-scrapers (recipe import and parsing): Focused, code-level.
9. Samsung Health (already on the S24; how its watch-phone split works): Focused.

**Wave 2: one premium trial at a time (highest value first)**
1. MacroFactor + MacroFactor Workouts (adaptive expenditure, check-ins, workout app): Deep, needs about 2+ weeks of
   backfilled data.
2. Alpha Progression (progression algorithm, RIR-based coaching): Deep.
3. RP Hypertrophy (feedback-driven volume and mesocycles): Deep.
4. Fitbod (generated workouts, recovery model): Deep.
5. Cal AI, then SnapCalorie, then Foodvisor (photo logging accuracy on the same test photo set): Focused each.
6. Gravl, JuggernautAI and Boostcamp: Focused each.
7. YAZIO, Lifesum and Lose It! (onboarding, retention design, fasting): Focused, one representative deep.
8. Eat This Much, Mealime and Samsung Food (meal-plan generation, groceries): Focused.
9. Medisafe and MyTherapy (adherence UX, interaction warnings, refill reminders): Focused.
10. Bearable and Welltory (symptom and correlation insights; relevant to the cycle and recovery modules): Focused.

**Wave 3: brief checks** (largely covered by the representatives above): StrongLifts, FitNotes, JEFIT, StrengthLog,
Gymus, Calistree, Muscle & Motion (licensing of anatomy content matters), FatSecret, MyNetDiary, Fitia, Prospre,
SuperCook, Plan to Eat, Kitchen Stories, AnyList, Paprika, Recipe Keeper, WaterMinder, Structured, TickTick, Finch,
Sleep as Android, Health Sync, TrainingPeaks, Strava (watch-app UX only; its API bans AI use), Garmin Connect, Zepp,
Mi Fitness, Oura, WHOOP and Withings (from documentation unless you own the device).

**Additions worth considering:**
- **Apple Fitness+/Workout app** (documentation): watch workout UX benchmark.
- **Ladder / Future:** coached-training UX.
- **Noom:** behavioural nutrition coaching.
- **Open Wearables** (open-source wearable aggregator): integration architecture reference.

## 7. What I need from you (minimal)

1. **A research Google account** (new, not your personal one), signed in once on the Play Store emulator by you.
   Trials then run under it and keep 60 apps' health permissions off your real phone.
2. **A payment method on that account**, or yours via family purchase. You start each trial when I say "ready" and
   cancel by the date I give.
3. **A yes or no on using the S24** for camera and real-sensor spot checks of specific apps (uninstalled afterwards,
   no real health data granted).
4. **Optional:** more RAM. 16 GB is tight for Android Studio plus two emulators; it works if I close the IDE during
   research.
5. **Later, for iOS:** the decisions in deliverable B §7.

## 8. Limitations (honest list)

- I work in turns. Long autonomous runs are possible, but anything needing a person (payment, sign-in, 2-step
  verification, CAPTCHA, device unlocked or awake) pauses that track. I continue with other tracks meanwhile.
- Black-box research can't reveal server-side models or exact formulas. Labelled as such.
- 7–14 day trials versus adaptive features needing weeks: partial findings unless backfilling works.
- iOS, watchOS and wearable vendors without devices can only be researched from documentation and videos.
- Licences: AGPL/GPL code is study-only; proprietary assets and texts are never copied.
- AI cost of research: screenshots and analysis use my session, not the €15/day API budget. Any scripted analysis
  using API models goes through `scripts/ai_budget.py` and stays within the cap.

## 9. Pre-screen of the named resources (to verify per repository or source before use)

| Resource | Likely licence / terms | Verdict |
|---|---|---|
| wger, Mealie, Tandoor, KitchenOwl | AGPL-3.0 | Study only |
| OpenNutriTracker, Waistline, openScale, Loop Habit Tracker | GPL-3.0 | Study only |
| Liftosaur | verify (source-available) | Study; reuse only if the licence allows |
| MedTimer, Open Food Facts mobile | verify (mostly Apache/GPL variants) | Study first |
| recipe-scrapers, ingredient-parser, Recipe Macros Scraper | MIT (verify) | Usable server-side for **personal** imports only (respects existing recipe rules) |
| OR-Tools, Horologist, Now in Android, Compose samples, Health/Wear samples, MediaPipe, LiteRT, ZXing | Apache-2.0 | Usable |
| Nordic Android BLE Library | BSD-3 | Usable (heart-rate straps) |
| ONNX Runtime, Hono | MIT | Usable |
| ML Kit | Google proprietary, free | Already used (on-device) |
| Supabase | Apache-2.0 | Not needed (Cloudflare chosen) |
| RevenueCat SDKs | MIT SDK; paid service above a revenue threshold; third party sees purchase data | Evaluate when iOS billing starts; our own verification is already designed |
| Maestro, Playwright | Apache-2.0 | Usable for UI tests (Maestro also runs iOS flows) |
| k6 | AGPL-3.0 (tool, not shipped) | Usable as a tool |
| MCP SDKs, Cloudflare Agents | MIT/Apache | Only if Myoza Connect needs them; the MCP bridge was removed by your decision |
| USDA FoodData Central | Public domain | In use |
| CoFID | UK Open Government Licence | In use |
| ANSES Ciqual | Etalab Open Licence 2.0 | Planned (server was down) |
| Open Food Facts | ODbL (separate layer) | In use |
| RepDB | Commercial licence, in-app only | In use |
| EFSA DRVs, EMA, AIFA | Public with reuse terms (attribution) | Reference values only |
| DailyMed | US public domain | Usable for medication names and labels |
| RxNorm | Partly requires a UMLS licence | Use the free subsets only after checking |
| ACSM | Copyrighted guidelines | Cite as a reference, never copy |
| "Focus Athletics" | unclear: did you mean **Focus Recipes** (already used, CC BY 4.0)? | Please clarify |
