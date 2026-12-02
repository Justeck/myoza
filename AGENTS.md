# AGENTS.md — instructions for AI coding agents working on Myoza

Read `docs/STATUS.md` first (current state, open work) and `docs/BLOCKERS.md`.

## What this is
Myoza: premium, local-first training and nutrition coach. Android phone app (`:app`) + Wear OS app (`:wear`),
shared Kotlin modules, a Cloudflare backend (`backend/cloudflare`) and web projects (`web/`). Owner: a single user during personal testing; designed for later commercial release.

## Module map
| Module | Purpose |
|---|---|
| `core/domain` | Pure Kotlin. Exercise catalogue, programme model, **event-sourced workout engine** (`session/`), progression, readiness, rep counter, validator, generator, model-discovery rules, Myoza Connect bundle, content model (`content/`), **nutrition** (engine, targets, recommender, week planner, label parser). All business rules live here and are unit-tested. |
| `core/data` | Room database (`MyozaDatabase`, v2), repositories (sessions, library, food diary), backup. Schemas exported to `core/data/schemas/`. |
| `core/sync` | Wearable Data Layer protocol (`WearProtocol.kt`) and `WorkoutController` (the only way to change a live workout). |
| `core/designsystem` | Palettes/themes, fonts, the vector exercise-demo rig (`demo/`). Shared by phone and watch. |
| `app` | Phone UI (Compose M3), AI layer (`ai/`), Health Connect, reminders, workout foreground service. |
| `wear` | Watch UI (Compose for Wear M3), sensors (HR via Health Services, accelerometer rep counting), tile. |
| `backend/firebase` | Firestore security rules + Local Emulator Suite config (accounts, cloud backup, feedback). |
| `backend/cloudflare` | Worker `api.myoza.app` (TypeScript) + D1: managed-AI gateway & ledger, billing, contributions & triage, releases, shares, admin API. Tests in `test/api_test.py`. |
| `web/site`, `web/admin` | myoza.app and the owner console (Cloudflare Pages, deployed by `scripts/deploy_web.py`). |
| `scripts/` | Content pipeline (`import_repdb.py`, `build_foods.py`, `name_foods.py`, `generate_recipes.py`, `build_recipes.py`, `content_pipeline.py`), translations, AI budget ledger (`ai_budget.py`), deploy, release. |

## Golden rules
1. **Never lose user data.** No `fallbackToDestructiveMigration`. Every DB version bump needs a Migration/AutoMigration and a test (see `docs/DATA_AND_MIGRATIONS.md`). Keep `applicationId = app.myoza` and the release keystore (`~/.myoza/`) forever.
2. Workout changes are **events** (`SessionEvent`) applied by `SessionReducer`; never mutate session rows directly. History edits are new events.
3. Never invent starting weights. Recommendations come from `ProgressionEngine` and real history only.
4. Strict user constraints (`UserProfile.constraints`, `strict = true`) must be validated (`ProgrammeValidator`) before any programme change from the AI, imports or the user is activated.
5. No secrets in git: API keys live in `~/.myoza/secrets.properties` (debug builds only) or encrypted on-device. Personal data lives in `~/.myoza/personal-assets/` (bundled into local builds only).
6. No voice prompts, no location permissions, no ads. Accounts are required, but the app must be **fully usable offline** after the first sign-in: anything needing the network goes through `AiQueue` / `CloudSyncWorker` and completes later. Each account has its own database file (`Accounts`).
7. All user-visible strings go in `res/values/strings.xml` (phone and watch). After adding English strings run `python -I scripts/translate.py` (fills missing translations only).
8. AI is optional: every AI feature needs a deterministic local fallback. Nutrition numbers always come from the engine; AI only names foods and estimates portions.
9. Licences: RepDB data is in-app only (never redistributed, no generative AI on its images, attribution kept); Open Food Facts stays a separate ODbL layer; recipes only from licensed/public-domain sources or Myoza originals.
10. Spending: every script AI call goes through `scripts/ai_budget.py` (shared ledger, daily cap). Provider keys for Myoza AI live only in Worker secrets, never in the app. Store billing only — no web payments.
11. Compatibility: every Myoza version must work with every other (old watch + new phone, older install restoring a newer backup, old app on the server). Formats only grow; follow `docs/COMPATIBILITY.md` (DATA_VERSION, lenient decoding, fixtures per release) for any change to stored or synced data, the watch protocol or the API.

## Build / test
```
./gradlew :core:domain:test                 # domain unit tests (fast, run often)
./gradlew assembleDebug                      # phone + watch debug APKs
./gradlew assembleRelease                    # signed release APKs (needs ~/.myoza/signing.properties)
(cd backend/firebase && npx firebase-tools emulators:start --project demo-myoza --only auth,firestore)   # local backend for debug builds
python scripts/drive.py emulator-5554 dump   # UI automation helper (see docs/TESTING.md)
python -I backend/cloudflare/test/api_test.py   # Worker API checks (against `npx wrangler dev --local`)
python -I scripts/deploy_web.py all             # site, console, content packs
```
JAVA_HOME: Android Studio JBR. Devices: the owner's Galaxy S24 Ultra + Galaxy Watch Ultra over wireless adb (PC hotspot; watch Wi-Fi sleeps off the charger), or emulators (phone `emulator-5554`, watch `emulator-5556`).
