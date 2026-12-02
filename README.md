<div align="center">

<img src="docs/assets/hero.png" alt="Myoza — training and nutrition coach for Android and Wear OS" width="100%" />

<br/>

# Myoza

**Your training and nutrition coach — on your phone and on your wrist.**<br/>
Guided workouts with honest progression, food tracking that respects your time, thousands of recipes, and an AI coach that sees the whole picture. Built for real gyms, including the ones without signal.

<br/>

[![CI](https://github.com/Justeck/myoza/actions/workflows/ci.yml/badge.svg)](https://github.com/Justeck/myoza/actions/workflows/ci.yml)
![Version](https://img.shields.io/badge/version-0.5.1-FF6B1F)
![Android](https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white)
![Wear OS](https://img.shields.io/badge/Wear%20OS-4%2B-4285F4?logo=wearos&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Cloudflare](https://img.shields.io/badge/Cloudflare-Workers%20%7C%20D1%20%7C%20Pages-F38020?logo=cloudflare&logoColor=white)
![Languages](https://img.shields.io/badge/i18n-9%20languages%20%2B%20RTL-FFB15C)
![License](https://img.shields.io/badge/license-proprietary-555)

[myoza.app](https://myoza.app) · [Features](#-features) · [Screenshots](#-screenshots) · [How it works](#-how-it-works) · [Myoza AI](#-myoza-ai) · [Build](#-getting-started) · [Docs](#-documentation)

</div>

---

## ✦ Why Myoza

Most fitness apps are a spreadsheet with buttons, and most nutrition apps are a calorie counter with ads. Myoza is one **coaching system**: a deterministic engine that plans, guides and progresses every session; a food diary that is fast enough to actually use; a watch that runs your sets and your water while the phone stays in your bag; and an AI coach that reads your training, recovery and nutrition together. Everything that can run on the device does — the cloud and the AI catch up when you're back online.

<table>
<tr>
<td width="33%" valign="top">

### 🏋️ Training that adapts
Import the plan your gym gave you (photo, PDF or text) or design one with the coach. Double progression from your real numbers, per machine — Myoza never invents a starting weight.

</td>
<td width="33%" valign="top">

### 🥗 Nutrition without the grind
Search 16,000 foods in 9 languages, scan a barcode or a label, snap a meal, or tap "your usual". Targets adapt weekly to your weight trend — with guardrails and one-tap undo.

</td>
<td width="33%" valign="top">

### ⌚ Phone ⇄ watch, one workout
Start a set on the watch, finish it on the phone. Both log the same event stream, so nothing is lost when Bluetooth drops. Water and your usual meals are one swipe away on the wrist.

</td>
</tr>
</table>

## ✨ Features

**Training**

| | |
|---|---|
| **Guided sessions** | Weigh-in, warm-up, sets with rest timers, optional cardio, cooldown — assembled from *your* programme. Adaptation phase for new lifters. |
| **Progression engine** | Double progression with reps-in-reserve, per-machine increments, readiness from sleep/HRV, plateau handling. Deterministic and unit-tested. |
| **Exercise library** | 713 exercises with start/finish illustrations, common mistakes, variations and alternatives — searchable in 9 languages and by machine names. |
| **Gym-plan import** | Photograph your gym's plan; Myoza transcribes, critiques and improves it, then you chat about changes before applying. |
| **Programme versions** | Every change (yours, the coach's, an import) is validated against your strict rules and stored as a reversible version. |

**Nutrition**

| | |
|---|---|
| **Food diary** | Generic database (USDA + UK CoFID, 16,084 foods named in 9 languages), barcodes via Open Food Facts, on-device label OCR, meal photos and plain-language descriptions. Missing nutrients stay *unknown*, never zero. |
| **Fast logging** | "Your usual" per meal, saved meals ("eggs on toast") in one tap, copy yesterday, quick add, water, Health Connect mirroring. |
| **Adaptive targets** | Formula start, then weekly adjustments from your weight trend and logged intake; training-day carb cycling that keeps the weekly total. Optional *no-numbers* mode. |
| **Recipes** | 1,800+ recipes in downloadable region packs (Americas, European, Mediterranean, Italian, Asian, African, World), nutrition calculated by the same engine, import from any recipe link. |
| **Ideas & week plan** | Local suggestions that fit what's left today — no AI needed. Optional 7-day plan with a shopping list. Allergies and diets are strict filters. |
| **Supplements & medications** | Evidence-graded supplement catalogue, your own schedule and reminders. Medications stay private and are never shared. |
| **Optional modules** | Alcohol & caffeine, fasting window, eating out, cycle-aware coaching — off by default, one card each. |

**Coach, content & platform**

| | |
|---|---|
| **AI coach** | Chat, post-workout and weekly reports, plan reviews and programme design — with training, recovery and nutrition context. |
| **My library** | "Make it mine" for exercises, workouts, recipes and programmes; your versions are never overwritten by official updates. |
| **Private share links** | Send a recipe, workout or programme to a friend; links expire after 90 days and can be revoked. |
| **Myoza Connect** | Import a `.myoza` file (or an AI assistant's reply) into your library; export everything you made. |
| **Contributions** | Templates you create can be sent to the review queue (disclosed, switchable, per-item private) — AI triage, owner review, versioned content releases. |
| **Offline-first** | Workouts, logging, recipes and the watch never need a connection; AI and backup requests queue and complete later. |

## 📱 Screenshots

<table>
<tr>
<td align="center"><img src="docs/assets/screens/food.png" width="200"/><br/><sub><b>Food</b></sub></td>
<td align="center"><img src="docs/assets/screens/workout.png" width="200"/><br/><sub><b>Guided set</b></sub></td>
<td align="center"><img src="docs/assets/screens/recipe.png" width="200"/><br/><sub><b>Recipe</b></sub></td>
<td align="center"><img src="docs/assets/screens/plan.png" width="200"/><br/><sub><b>Week plan</b></sub></td>
</tr>
<tr>
<td align="center"><img src="docs/assets/screens/recipes.png" width="200"/><br/><sub><b>Recipe packs</b></sub></td>
<td align="center"><img src="docs/assets/screens/exercise.png" width="200"/><br/><sub><b>Exercise guide</b></sub></td>
<td align="center"><img src="docs/assets/screens/review.png" width="200"/><br/><sub><b>Review weights</b></sub></td>
<td align="center"><img src="docs/assets/screens/coach.png" width="200"/><br/><sub><b>Coach</b></sub></td>
</tr>
<tr>
<td align="center"><img src="docs/assets/screens/today.png" width="200"/><br/><sub><b>Today</b></sub></td>
<td align="center"><img src="docs/assets/screens/library.png" width="200"/><br/><sub><b>Library</b></sub></td>
<td align="center"><img src="docs/assets/screens/watch-food.png" width="170"/><br/><sub><b>Watch · food</b></sub></td>
<td align="center"><img src="docs/assets/screens/watch-set.png" width="170"/><br/><sub><b>Watch · set</b></sub></td>
</tr>
</table>

<sub>Captured on a Galaxy S24 Ultra and Galaxy Watch Ultra (Myoza 0.5.0, test account).</sub>

## 🧠 How it works

```mermaid
flowchart LR
    subgraph Watch["⌚ Wear OS app"]
        WUI[Sets · rest · food page] --> WE[(Event log)]
        HS[Heart rate · rep counter] --> WUI
    end
    subgraph Phone["📱 Phone app"]
        UI[Compose UI] --> WC[WorkoutController]
        WC --> DB[(Room · events · diary · library)]
        DB --> ENG[Progression · targets ·<br/>recipe engine · recommender]
        ENG --> UI
        FOODS[(Bundled foods +<br/>exercise catalogue)] --> ENG
        AIQ[AI client + offline queue] --> UI
    end
    subgraph Cloud["☁️ Myoza cloud"]
        API[Worker api.myoza.app<br/>AI gateway · ledger · shares · contributions]
        D1[(D1)]
        PAGES[Pages · myoza.app · admin · content]
        FB[(Firebase Auth + Firestore backup)]
    end
    WE <-- "Wearable Data Layer<br/>(events, Lamport clock)" --> DB
    AIQ -- "Myoza AI (slot, ID token)" --> API --> LLM[(Model provider)]
    AIQ -. "own key (BYOK)" .-> LLM
    API --- D1
    UI -- "recipe packs" --> PAGES
    DB <-- "backup when online" --> FB
```

- **Event-sourced workouts.** Every action is an immutable `SessionEvent` with a Lamport clock; phone and watch replay the same stream and converge after any disconnection.
- **Deterministic core, AI on top.** Progression, targets, recipe nutrition, suggestions and the week plan run locally and are unit-tested. The AI names foods, estimates portions, explains and proposes — the numbers always come from the engine.
- **One content model.** Official, licensed, imported, forked and personal content share one shape with provenance; personal versions are never overwritten.
- **Accounts without lock-in.** Each account has its own on-device database; deleting an account removes the cloud backup and unlinks every server record.

## 🤖 Myoza AI

| | Free | Own key | Myoza AI |
|---|---|---|---|
| Workouts, progression, watch | ✓ | ✓ | ✓ |
| Food diary, barcode, label OCR, recipes, suggestions, week plan | ✓ | ✓ | ✓ |
| Coach, reports, plan reviews, meal photos | — | ✓ your provider | ✓ monthly allowance |
| Price | free | provider cost | €3.99/month via Google Play / App Store |

- **Server-side keys.** Myoza AI goes through the gateway at `api.myoza.app`: the app asks for a *slot* (cheap / balanced / top) and the server picks the model. Provider keys never ship in the app.
- **Honest allowance.** Every request reserves its estimated cost and settles the real one in a ledger; the allowance is shown as "about N meal photos left". Credit packs are sold at cost and nothing is ever charged automatically. Typical use costs about **€0.60/month** ([benchmarks](docs/AI_COSTS.md)).
- **Caps everywhere.** Per-minute, per-user-day and global daily caps; the owner console shows spend, revenue and contribution margin.

## 🔐 Privacy

- Your diary, workouts, body data and photos live on your phone; cloud backup is per user and optional to restore.
- AI requests send only what the request needs; the coach's context is documented in the [privacy policy](https://myoza.app/privacy).
- Medications are never shared or contributed. Share links carry templates only.
- No ads, no third-party analytics, no location permission. Account deletion: in the app or at [myoza.app/delete-account](https://myoza.app/delete-account).

## 🧱 Tech stack

| Layer | Technology |
|---|---|
| Language & build | Kotlin 2.4 · Gradle 9 · AGP 9 · KSP |
| UI | Jetpack Compose · Material 3 · Compose for Wear OS (M3) · Tiles |
| Data | Room (exported schemas, migration tests) · kotlinx.serialization · bundled SQLite food database |
| Devices | Wearable Data Layer · Health Services · Health Connect (read + nutrition/hydration write) · WorkManager |
| On-device ML | ML Kit text recognition (labels), barcode scanner, subject segmentation & pose (progress photos) |
| Cloud | Cloudflare Workers + D1 (AI gateway, ledger, shares, contributions, releases) · Pages (site, console, content) · Firebase Auth + Firestore (accounts, backup) |
| AI | OpenAI Responses (managed) · OpenAI / Anthropic / Gemini (own key) — strict JSON-schema outputs |

<details>
<summary><b>Repository layout</b></summary>

```
core/domain        Pure Kotlin: exercise catalogue, programmes, event-sourced sessions, progression,
                   nutrition engine, targets, recommender, week planner, label parser, content model
core/data          Room database (v2), repositories (sessions, library, food diary), backup/restore
core/sync          Wearable Data Layer protocol and WorkoutController
core/designsystem  Themes, typography, vector exercise-demo rig (shared by phone and watch)
app                Phone app: training, food, recipes, coach, library, accounts, sync, Health Connect
wear               Watch app: home, sets & rest, food page, sensors, tile
backend/cloudflare Worker (TypeScript), D1 migrations, API tests
backend/firebase   Firestore security rules and emulator configuration
web/site           myoza.app (landing, privacy, terms, credits, share links, account deletion)
web/admin          Owner console (overview, submissions, releases, pricing, promotions, costs, audit)
scripts            Content pipeline (foods, recipes, translations), deploy, AI budget ledger, release
docs               Architecture, sync, AI, nutrition, data, testing, store readiness, status
```
</details>

## 🚀 Getting started

**Requirements:** Android Studio (JBR 21), Android SDK 37, an Android 11+ phone and optionally a Wear OS 4+ watch. Node 20+ and Python 3.12+ for the backend and content scripts.

```bash
./gradlew :core:domain:test          # domain unit tests (progression, nutrition, planner, …)
./gradlew assembleDebug              # phone + watch debug APKs
```

Configuration and licensed assets live **outside the repository** in `~/.myoza/` (never committed):

| Path | Contents |
|---|---|
| `~/.myoza/firebase.properties` | Firebase project id, API key, app id (without it, debug builds use the Firebase Local Emulator Suite) |
| `~/.myoza/generated/repdb-assets`, `food-assets` | Exercise illustrations/texts and `foods.db`, built by `scripts/import_repdb.py` and `scripts/build_foods.py` |
| `~/.myoza/cloudflare.properties` | Scoped Cloudflare token for `scripts/deploy_web.py` |
| `~/.myoza/secrets.properties`, `signing.properties` | Debug-only AI key, release signing |

Backend:

```bash
cd backend/cloudflare && npx wrangler dev --local     # Worker + local D1
python -I backend/cloudflare/test/api_test.py         # end-to-end API checks
python -I scripts/deploy_web.py all                   # site, console and content packs (Cloudflare Pages)
```

Release signing and installation on phone and watch: [docs/INSTALL.md](docs/INSTALL.md).

## 🧪 Testing

- **Unit:** 59 domain tests (session engine, progression, nutrition engine, targets, label parser, week planner, Connect format).
- **Instrumented:** Room migrations and repositories on a real device.
- **API:** 51 end-to-end checks against the Worker (ledger, caps, purchases, contributions, triage, releases, shares, deletion).
- **Devices:** feature passes on a Galaxy S24 Ultra + Galaxy Watch Ultra; see [docs/TESTING.md](docs/TESTING.md) and [docs/STATUS.md](docs/STATUS.md).

## 📚 Documentation

| Guide | |
|---|---|
| [Architecture](docs/ARCHITECTURE.md) | Modules, data flow and design decisions |
| [Sync](docs/SYNC.md) | Phone ⇄ watch protocol and conflict handling |
| [AI](docs/AI.md) · [AI costs](docs/AI_COSTS.md) | Providers, routing, managed AI, benchmarks |
| [Compatibility](docs/COMPATIBILITY.md) | How phone, watch, cloud and server stay compatible across versions |
| [Nutrition plan](docs/NUTRITION_PLAN.md) | Food data, engine, targets, recipes, decisions |
| [Backend](docs/BACKEND.md) | Worker, ledger, accounts, console, security |
| [Data & migrations](docs/DATA_AND_MIGRATIONS.md) | Schema rules and how to evolve them safely |
| [Testing](docs/TESTING.md) | Automated suites and device verification |
| [Store readiness](docs/STORE.md) | Listing, Data safety, Health Connect, subscriptions |
| [Install](docs/INSTALL.md) | Installing signed builds on phone and watch |
| [Status](docs/STATUS.md) · [Backlog](docs/BACKLOG.md) · [Blockers](docs/BLOCKERS.md) | Where things stand |
| [AGENTS.md](AGENTS.md) | Rules for AI coding agents working on this repo |

## 🗺️ Roadmap

- [x] Guided workouts with phone ⇄ watch control, progression engine
- [x] AI coach, reports, gym-plan import and review
- [x] Accounts, cloud backup, offline request queue
- [x] Nutrition: diary, barcode/label/photo logging, adaptive targets, recipes, week plan, supplements
- [x] Myoza AI (managed gateway, allowance ledger), owner console, contributions and content releases
- [x] Personal library, Make it mine, private share links, Myoza Connect
- [ ] Google / Apple sign-in enabled in production
- [ ] Real store billing (Play / App Store accounts)
- [ ] Physical gym validation of rep counting and heart rate
- [ ] Play Store release

## 🙏 Data credits

Exercise data by **RepDB** (repdb.co) — used in-app under licence. Food composition: **USDA FoodData Central** (public domain) and **UK CoFID** (Open Government Licence v3.0). Packaged products: **Open Food Facts** (ODbL). Recipes include **Focus Recipes v1.0** (CC BY 4.0, adapted) alongside Myoza originals. Full list: [myoza.app/credits](https://myoza.app/credits).

---

<div align="center">
<sub>© 2026 Myoza. All rights reserved. Proprietary software — see <a href="LICENSE">LICENSE</a>.</sub>
</div>
