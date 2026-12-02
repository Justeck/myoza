# Architecture

```
            ┌──────────── core/domain (pure Kotlin, unit-tested) ────────────┐
            │ model · session (events/reducer/planner) · progression ·       │
            │ readiness · sensors.RepCounter · programme (validator, changes, │
            │ generator, templates) · summary · connect bundle · content     │
            │ model · nutrition (engine, targets, recommender, week planner, │
            │ label parser)                                                 │
            └───────────────▲───────────────────────────▲────────────────────┘
                            │                           │
     core/data (Room, repos, backup)      core/designsystem (themes, fonts, demo rig)
                            ▲                           ▲
                     core/sync (Data Layer protocol, WorkoutController)
                      ▲                                  ▲
   app (phone: Compose M3, training, food,       wear (Compose for Wear M3, Health Services HR,
        recipes, coach, library, AI client,           accelerometer rep counting, food page, tile,
        Health Connect, reminders, service)           ongoing activity)

   backend/cloudflare (Worker + D1: AI gateway, ledger, shares, contributions, releases)
   web/site · web/admin · content packs (Cloudflare Pages)   backend/firebase (Auth, Firestore backup)
```

## Key decisions
- **Native Kotlin + Jetpack Compose / Compose for Wear OS.** Best fidelity on Samsung devices; shared Kotlin domain keeps logic in one place. KMP-ready (domain has no Android deps) for a future iOS app.
- **Event sourcing for workouts.** Each action is an immutable `SessionEvent` with a Lamport clock. `SessionReducer.replay()` is deterministic and idempotent, so phone and watch converge regardless of delivery order or duplicates. Timers store absolute end times, so both devices show the same countdown.
- **Local-first.** Room on each device; the watch keeps its own event log so workouts continue offline. Backups are JSON (`.myoza-backup`).
- **Manual DI** (`AppContainer`, `WearContainer`) — explicit and easy for future agents to follow.
- **AI behind a gateway class** (`AiService`) with provider clients over official REST APIs, structured outputs validated locally, usage tracking, rate guards and deterministic fallbacks.
- **No cloud yet.** Backend foundations are documented in `docs/BACKEND.md` (Supabase/Postgres schema, auth, sync), not deployed.

## Data flow of a set
1. User taps Start Set (phone or watch) → `WorkoutController.dispatch(SetStarted)` → Room insert → Data Layer DataItem `/rm/ev/{session}/{event}`.
2. Other device's `WearableListenerService` receives it → `onRemote()` → Room insert (dedup by id) → UI recomposes from `SessionReducer.replay`.
3. End Set → rest starts at the absolute timestamp; the watch attaches sensor reps/HR via `SetObserved` if the phone ended the set.
4. Confirmation (reps, weight, difficulty) → projection into `set_records` → progression and analytics.
5. Session end → local `WorkoutSummary` → AI report (async, retried) → notifications.
