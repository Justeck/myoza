# AGENTS.md — instructions for AI coding agents working on Myoza

Read `docs/STATUS.md` first (current state, open work) and `docs/BLOCKERS.md`.

## What this is
Myoza: premium, local-first AI fitness companion. Android phone app (`:app`) + Wear OS app (`:wear`),
shared Kotlin modules. Owner: a single user during personal testing; designed for later commercial release.

## Module map
| Module | Purpose |
|---|---|
| `core/domain` | Pure Kotlin. Exercise catalogue, programme model, **event-sourced workout engine** (`session/`), progression, readiness, rep counter, validator, generator, Myoza Connect format. All business rules live here and are unit-tested. |
| `core/data` | Room database (`MyozaDatabase`), repositories, backup. Schemas exported to `core/data/schemas/`. |
| `core/sync` | Wearable Data Layer protocol (`WearProtocol.kt`) and `WorkoutController` (the only way to change a live workout). |
| `core/designsystem` | Palettes/themes, fonts, the vector exercise-demo rig (`demo/`). Shared by phone and watch. |
| `app` | Phone UI (Compose M3), AI layer (`ai/`), Health Connect, reminders, workout foreground service. |
| `wear` | Watch UI (Compose for Wear M3), sensors (HR via Health Services, accelerometer rep counting), tile. |
| `tools/connect-cli` | JVM CLI exposing the domain validator (used by the MCP bridge). |
| `mcp` | Local stdio MCP bridge (Node). |

## Golden rules
1. **Never lose user data.** No `fallbackToDestructiveMigration`. Every DB version bump needs a Migration/AutoMigration and a test (see `docs/DATA_AND_MIGRATIONS.md`). Keep `applicationId = app.myoza` and the release keystore (`~/.myoza/`) forever.
2. Workout changes are **events** (`SessionEvent`) applied by `SessionReducer`; never mutate session rows directly. History edits are new events.
3. Never invent starting weights. Recommendations come from `ProgressionEngine` and real history only.
4. Strict user constraints (`UserProfile.constraints`, `strict = true`) must be validated (`ProgrammeValidator`) before any programme change from the AI, imports or the user is activated.
5. No secrets in git: API keys live in `~/.myoza/secrets.properties` (debug builds only) or encrypted on-device. Personal data lives in `~/.myoza/personal-assets/` (bundled into local builds only).
6. No voice prompts, no location permissions, no ads, no account requirement.
7. All user-visible strings go in `res/values/strings.xml` (phone and watch). After adding English strings run `python -I scripts/translate.py` (fills missing translations only).
8. AI is optional: every AI feature needs a deterministic local fallback.

## Build / test
```
./gradlew :core:domain:test                 # domain unit tests (fast, run often)
./gradlew assembleDebug                      # phone + watch debug APKs
./gradlew assembleRelease                    # signed release APKs (needs ~/.myoza/signing.properties)
./gradlew :tools:connect-cli:installDist && (cd mcp && npm install && node test.mjs)
python scripts/drive.py emulator-5554 dump   # UI automation helper (see docs/TESTING.md)
```
JAVA_HOME: Android Studio JBR. Emulators: phone `emulator-5554`, watch `emulator-5556` (paired via Wear OS app, `adb forward tcp:5601 tcp:5601`).
