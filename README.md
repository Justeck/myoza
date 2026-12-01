<div align="center">

<img src="docs/assets/hero.png" alt="Myoza — AI strength coach for Android and Wear OS" width="100%" />

<br/>

# Myoza

**The strength coach that lives on your wrist and in your pocket.**<br/>
Guided workouts, honest progression and a personal AI coach — built for real gyms, including the ones without signal.

<br/>

[![CI](https://github.com/Justeck/myoza/actions/workflows/ci.yml/badge.svg)](https://github.com/Justeck/myoza/actions/workflows/ci.yml)
![Android](https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white)
![Wear OS](https://img.shields.io/badge/Wear%20OS-4%2B-4285F4?logo=wearos&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Firebase](https://img.shields.io/badge/Firebase-Auth%20%7C%20Firestore-FFCA28?logo=firebase&logoColor=black)
![Languages](https://img.shields.io/badge/i18n-9%20languages%20%2B%20RTL-FF6B2C)
![License](https://img.shields.io/badge/license-proprietary-555)

[Features](#-features) · [Screenshots](#-screenshots) · [How it works](#-how-it-works) · [AI](#-ai-coach) · [Offline](#-offline-first) · [Build](#-getting-started) · [Docs](#-documentation)

</div>

---

## ✦ Why Myoza

Most fitness apps are either a spreadsheet with buttons or a chatbot with a timer. Myoza is a **training system**: a deterministic engine that plans, guides and progresses every session, a watch that runs the set while your phone stays in your bag, and an AI coach — your choice of ChatGPT, Claude or Gemini — that explains, critiques and adapts. Everything works without a connection; the cloud and the AI catch up when you're back online.

<table>
<tr>
<td width="33%" valign="top">

### 🎯 Personal from minute one
Sign up, tell Myoza about yourself, connect your AI and either **import the plan your gym gave you** (photo, PDF or text) or design one with the coach. No two programmes look alike.

</td>
<td width="33%" valign="top">

### ⌚ Phone ⇄ watch, one workout
Start a set on the watch, finish it on the phone. Both devices log the same event stream, so nothing is lost when Bluetooth drops — or when you're three floors underground.

</td>
<td width="33%" valign="top">

### 📈 Progress you can trust
Double progression from your real numbers, per machine. Myoza never invents a starting weight and never confuses a heavier pin with a stronger muscle.

</td>
</tr>
</table>

## ✨ Features

| | |
|---|---|
| **Guided sessions** | Weigh-in, warm-up, sets with rest timers, optional cardio blocks, cooldown and wellness stages — assembled from *your* programme and preferences. |
| **Discreet Set Mode** | Pure-black phone screen with a single dim *End set* button; haptics instead of sounds. |
| **Complete set logging** | Weight, reps, difficulty (1–5 ↔ RIR), timing, discomfort, notes, watch rep estimate and heart rate. |
| **Busy machine?** | Postpone, swap or substitute in two taps — alternatives come from a curated exercise graph. |
| **Gym-plan review** | Photograph your *scheda*. The coach transcribes it, judges it against your goals, level, schedule and equipment, proposes an improved version with every change explained — and you choose. Ask follow-up questions and adjust either plan in chat. |
| **Machine & scale scan** | Snap the name plate and weight stack; Myoza reads it, looks up the model's specs online and fills the form. Same for body-composition scales. |
| **Progress photos, aligned** | Optional on-device analysis removes the background and normalises pose, scale and lighting so photos from different days are actually comparable. Photos never leave the phone. |
| **Weight goals that fit you** | Karting class, fight weigh-in, lightweight rowing, a competition class or a simple limit — the calculator and its icon adapt to your goal. |
| **Body & health** | Configurable scale profiles, circumferences, Health Connect (sleep, HRV, resting HR, steps) and a readiness estimate. |
| **Library** | 45+ machine, cable and free-weight exercises with original animated demos, set-up steps, cues and the most common mistake — plus "Ask the coach" per exercise. |
| **Feedback loop** | In-app suggestions reach the developer both verbatim and as an implementation-ready prompt. |
| **Made for everyone** | 9 languages including Arabic (RTL), a separate language for gym terminology, 6 themes. |

## 📱 Screenshots

<div align="center">
<table>
<tr>
<td align="center"><img src="docs/assets/screens/today.png" width="200"/><br/><sub><b>Today</b></sub></td>
<td align="center"><img src="docs/assets/screens/workout.png" width="200"/><br/><sub><b>Guided set</b></sub></td>
<td align="center"><img src="docs/assets/screens/plan-review.png" width="200"/><br/><sub><b>Gym-plan review</b></sub></td>
<td align="center"><img src="docs/assets/screens/library.png" width="200"/><br/><sub><b>Exercise library</b></sub></td>
</tr>
<tr>
<td align="center"><img src="docs/assets/screens/signin.png" width="200"/><br/><sub><b>Account</b></sub></td>
<td align="center"><img src="docs/assets/screens/ai-setup.png" width="200"/><br/><sub><b>Connect your AI</b></sub></td>
<td align="center"><img src="docs/assets/screens/body.png" width="200"/><br/><sub><b>Body & goals</b></sub></td>
<td align="center"><img src="docs/assets/screens/watch.png" width="200"/><br/><sub><b>Wear OS</b></sub></td>
</tr>
</table>
</div>

## 🧠 How it works

```mermaid
flowchart LR
    subgraph Watch["⌚ Wear OS app"]
        WUI[Set & rest UI] --> WE[(Event log)]
        HS[Health Services<br/>heart rate] --> WUI
        ACC[Accelerometer<br/>rep counter] --> WUI
    end
    subgraph Phone["📱 Phone app"]
        UI[Compose UI] --> WC[WorkoutController]
        WC --> PE[(Room · event log)]
        PE --> ENG[Progression &<br/>planning engine]
        ENG --> UI
        AIQ[AI gateway<br/>+ offline queue] --> UI
        SYNC[Cloud sync worker]
    end
    WE <-- "Wearable Data Layer<br/>(events, Lamport clock)" --> PE
    AIQ <-- "your API key" --> LLM[(ChatGPT · Claude · Gemini)]
    SYNC <-- "when online" --> FB[(Firebase Auth<br/>+ Firestore)]
```

- **Event-sourced workouts.** Every action is an immutable `SessionEvent` with a Lamport clock; both devices replay the same stream, so they converge after any disconnection.
- **Deterministic core, AI on top.** Planning, progression, readiness and summaries run locally and are unit-tested. The AI explains and proposes; every programme change is validated against the athlete's strict rules and stored as a new, reversible version.
- **Accounts without lock-in.** Each account has its own on-device database; signing out never mixes or deletes anyone's data, and the cloud copy restores everything on a new phone.

## 🤖 AI coach

Bring your own key — Myoza calls the provider directly, so there's no middleman and no subscription.

| | Cheapest (quick tasks) | Balanced (Economy analysis) | Top (Max analysis) |
|---|---|---|---|
| **OpenAI** | Luna | Sol | Astra |
| **Anthropic** | Haiku | Sonnet | Fable |
| **Google** | Gemini Hydrogen | Gemini Neon | Gemini Carbon |

- **Always the newest models.** Myoza reads each provider's live model list daily and picks the latest release of each line automatically — new generations are adopted without an app update.
- **Smart routing.** Simple tasks (chat, briefs, Q&A, photo reading) always use the cheapest model; reports, plan reviews and programme design use the balanced model on *Economy* and the top model on *Max*. Chat starts cheap and escalates only when a question needs real judgement.
- **Transparent cost.** Measured token usage drives a live monthly estimate (typically **$0.40–1.70 / month**) and a per-call ledger.
- **Optional by design.** Without a key Myoza still guides every workout and progresses your weights.

## 📶 Offline-first

Gyms are often basements. Myoza treats the network as a bonus:

- Sign in once; afterwards the app opens and works fully offline until you choose to sign out.
- Workouts, logging, progression, the watch and the exercise library never need a connection.
- Anything that does — coach replies, plan reviews, photo scans, feedback, cloud backup — is **queued on the device** and completed automatically when reception returns, with a notification.

## 🔐 Privacy

- API keys are encrypted with the Android Keystore, never logged and excluded from backups.
- Progress photos and their analysis stay on the device.
- Cloud data is isolated per user by Firestore security rules ([`backend/firebase/firestore.rules`](backend/firebase/firestore.rules)).
- No ads, no third-party analytics, no location permissions.

## 🧱 Tech stack

| Layer | Technology |
|---|---|
| Language & build | Kotlin 2.4 · Gradle 9 · AGP 9 · KSP |
| UI | Jetpack Compose · Material 3 · Compose for Wear OS (M3) · Tiles |
| Data | Room (exported schemas, migration tests) · kotlinx.serialization |
| Devices | Wearable Data Layer · Health Services · Health Connect · WorkManager |
| On-device ML | ML Kit subject segmentation & pose detection |
| Cloud | Firebase Authentication · Cloud Firestore (offline queue + background sync) |
| AI | OpenAI Responses · Anthropic Messages · Gemini `generateContent` — strict JSON-schema outputs |

<details>
<summary><b>Project structure</b></summary>

```
core/domain        Pure Kotlin: exercise catalogue, programme model, event-sourced session engine,
                   progression, readiness, rep counter, validator, model-discovery rules (unit-tested)
core/data          Room database, repositories, backup/restore
core/sync          Wearable Data Layer protocol and WorkoutController
core/designsystem  Themes, typography, vector exercise-demo rig (shared by phone and watch)
app                Phone app: UI, AI gateway & offline queue, accounts & cloud sync, Health Connect,
                   reminders, plan review, photo tools
wear               Watch app: set/rest UI, sensors, tile
backend/firebase   Firestore security rules and emulator configuration
scripts            Release, translation, UI automation and feedback-digest tools
docs               Architecture, sync, AI, data, testing and status documentation
```
</details>

## 🚀 Getting started

**Requirements:** Android Studio (JBR 21), Android SDK 37, an Android 11+ phone or emulator and optionally a Wear OS 4+ watch.

```bash
./gradlew :core:domain:test          # fast domain unit tests
./gradlew assembleDebug              # phone + watch debug APKs
```

Debug builds talk to the **Firebase Local Emulator Suite** when no project is configured:

```bash
cd backend/firebase && npx firebase-tools emulators:start --project demo-myoza --only auth,firestore
```

For a real backend, put `projectId`, `apiKey` and `appId` in `~/.myoza/firebase.properties`. Without it, release builds run in local-account mode. Release signing and installation are covered in [docs/INSTALL.md](docs/INSTALL.md).

## 📚 Documentation

| Guide | |
|---|---|
| [Architecture](docs/ARCHITECTURE.md) | Modules, data flow and design decisions |
| [Sync](docs/SYNC.md) | Phone ⇄ watch protocol and conflict handling |
| [AI](docs/AI.md) | Providers, model discovery, routing, costs |
| [Backend](docs/BACKEND.md) | Accounts, cloud sync, security rules, feedback pipeline |
| [Data & migrations](docs/DATA_AND_MIGRATIONS.md) | Schema rules and how to evolve them safely |
| [Testing](docs/TESTING.md) | Automated suites, emulator and device verification |
| [Install](docs/INSTALL.md) | Installing signed builds on phone and watch |
| [Status](docs/STATUS.md) · [Blockers](docs/BLOCKERS.md) | Where things stand |
| [AGENTS.md](AGENTS.md) | Rules for AI coding agents working on this repo |

## 🗺️ Roadmap

- [x] Guided workouts with phone ⇄ watch control
- [x] AI coach with live model discovery and cost-aware routing
- [x] Accounts, cloud backup and offline request queue
- [x] Gym-plan import, critique and improvement
- [ ] Server-side AI option (no personal API key needed)
- [ ] Shareable PDF plans
- [ ] Play Store release

---

<div align="center">
<sub>© 2026 Myoza. All rights reserved. Proprietary software — see <a href="LICENSE">LICENSE</a>.</sub>
</div>
