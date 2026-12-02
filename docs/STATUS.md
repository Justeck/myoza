# Myoza — build status

_Last updated 2 Dec 2026, version 0.5.1 (Myoza)._

## 0.5.0 — Myoza: nutrition, personal content, managed AI (verified on the S24 Ultra + Galaxy Watch Ultra)
Real = exercised on the physical devices or live infrastructure. Mock = simulated; never reported as real.
- **Brand & package**: Myoza, `app.myoza`, two-tone M mark; myoza.app (site), admin.myoza.app (owner console), api.myoza.app (Worker) live on Cloudflare free.
- **Exercises**: RepDB catalogue (708) with illustrations, 9 languages, search/filters/variations, custom exercises (unverified flag). Real.
- **Food**: 16,084 generic foods (USDA + CoFID) named in 9 languages, search, portions, barcode (Open Food Facts), label OCR, meal photo / describe (managed AI), water, usual items, copy meals, Health Connect nutrition + hydration write. Real.
- **Targets**: formula start, weekly adaptive check-in with notification + undo, training-day cycling, no-numbers mode. Check-in logic unit-tested; the weekly notification needs a week of real data.
- **Recipes**: downloadable region packs (Focus Recipes CC BY 4.0 + Myoza originals), local suggestions without AI, recipe editor, Make it mine, import from a link (schema.org). Import, editor and pack download real (1,861 recipes in 7 packs live on content.myoza.app; a daily pipeline adds more).
- **Supplements & medications**: evidence-graded catalogue, personal schedule with user-set reminders; medications private, never shared.
- **Optional modules** (off by default): alcohol & caffeine, fasting window, eating out, cycle-aware coaching. Real (UI + logging).
- **Cycle tracking** (optional module, 2 Dec): start/end periods with undo, edit/delete any period, month calendar (logged, expected, fertile/ovulation estimates), day log (flow, 14 symptoms, energy, note), averages and regularity, phase tips, reminder before the expected start (generic text on the lock screen), coach sees the phase only if allowed, delete-all. 11 unit tests; start → remove → undo, day log and settings verified on the S24. Earlier single-button data migrates automatically.
- **Cycle import from Samsung Health / Health Connect** (2 Dec): read-only, opt-in from the Cycle screen; periods and flow merge with own entries (own entries win, removed imports stay removed), automatic re-import in the background. Real Health Connect read path verified on the emulator with SIMULATED records (instrumented test, emulator-only); permission screen and the decline path verified on the S24. Allowing access on the S24 is left to the owner.
- **Version compatibility (0.5.1)**: lenient decoding everywhere (unknown fields, enum values and event types never fatal), unknown fields preserved on write, older installs never overwrite a cloud backup from a newer one (`dataVersion`), backups from before the rename restore, phone↔watch version exchange with "update the watch/phone" notices, server `/v1/config` + `426 update_required` (account deletion always allowed), update notice on Today. Fixture suite per release (`compat/0.5.1`), CompatTest (7) + WearCompatTest (4) + 6 API checks. Fixed: signing in with a 0.4.x backup failed with "Couldn't download your data". See docs/COMPATIBILITY.md.
- **Real-device checks (2 Dec, owner present)**: Health Connect cycle import on the S24 with the owner's account — both permission screens (cycle data + history before 2 Nov) granted, import ran, Samsung Health holds no cycle records on this phone (correct "nothing to import" message). Watch heart-rate permission confirmed. The scripted home watch session (B12) is still pending; the owner takes the S24 and watch away until the final hardware test.
- **Coach**: sees training, recovery, nutrition, supplements and user-logged medications; reports include nutrition.
- **Personal content**: My library, Make it mine for recipes/workouts, start a saved workout, use a saved programme, private share links (90 days, revocable). Real end to end (link created, opened, saved).
- **Contributions**: templates sent to the review queue by default (disclosed, global switch, per-item private); AI triage + owner console. Backend tested (51/51 API checks); production triage verified.
- **Managed AI**: €3.99 plan + allowance via store billing — **sandbox purchases only** (Play/App Store verification returns 501 until store accounts exist). Gateway calls are real (dev OpenAI project, capped).
- **Watch**: Food page (kcal/protein, +250 ml water, usual items, due supplements). Real round trip.
- **Week plan + shopping list** (optional, local): 7 days sized to targets, no repeats within 3 days, shopping list with checkboxes/share. Unit-tested and real on the S24.
- **Official content releases**: console-published packages reach the app (sha256-verified, rollback-aware); backend tested, app sync not yet exercised with a real published release.
- **Google sign-in**: implemented (Credential Manager → Firebase); hidden until the Google provider is enabled in Firebase (B7).
- **Release size**: phone 67.0 MB (food DB with 9-language names: 37.6 MB raw, 9.2 MB compressed), watch 4.3 MB (limit 128 MB).
- **Verified on the S24 / Watch Ultra on 2 Dec (real)**: recipe pack download from content.myoza.app (1,861 recipes in 7 packs, photos), week plan + shopping list, meal photo from gallery (salmon/quinoa/asparagus → 550 kcal), saved meals (save + one-tap log), Myoza Connect file import (3 items) and export (52 KB), coach answers using nutrition context (protein, caffeine), phone↔watch start/begin/discard sync (watch returns to rest day), exercise "Make it mine" with illustration kept.
- **Tests**: 71 unit tests + 4 instrumented (S24) + 51 API checks, all passing.
- **Firebase project `myoza-app`** (2 Dec): new project under the Myoza name, EU (`eur3`); both accounts imported with their original user ids and password hashes (sign-in with the existing password verified), Firestore copied and checksum-verified, Worker/console/app switched, cloud sync verified on the S24.
- **Release signing**: new key `CN=Myoza` (release APKs in `dist/Myoza-*-0.5.0.apk`).
- **Personal seed**: `~/.myoza/personal-assets/seed/personal.myoza` (the file still had the old extension, so new installs skipped the owner's personal setup — fixed).
- **Fixed today**: watch kept a discarded workout; "~0 min" on watch for unscheduled sessions; coach missing caffeine; production contribution triage never ran (needed a user allowance); exercise edits dropped fork data; deep links on cold start.


## History — 0.4.x, verified on emulators (Medium Phone API 37 + Wear OS XL Round API 37, paired)
- **Domain core**: event-sourced session engine (Lamport-ordered, idempotent replay), deterministic double progression, readiness, rep counter, programme validator/generator, model-discovery rules — 44 unit tests.
- **Data**: Room v1 schema (exported, migration test), backup/restore, `.myoza` bundles, personal seed from `~/.myoza/personal-assets` — 3 instrumentation tests.
- **Phone app**: onboarding (personal setup, guided cards, AI chat), Today, review weights, guided workout (prepare, weigh-in, warm-up, lifting, Discreet Set Mode, confirm + rest, busy machine, extra sets, cycling, cooldown, sauna), local summary, AI reports (post-workout, Friday, Monday) and coach chat, programme versions + restore, gym-plan (scheda) import with critique/improvement/chat, progress, library with 20 animated demos, body / weigh-ins / goal-based weight limit (karting, fight, rowing…), on-device progress-photo alignment, machine & scale photo scan, Health Connect, reminders, themes, 9 UI languages + separate machine-terminology language, Arabic RTL.
- **Watch app**: home/today, start workout, sets with HR and rep estimate, weight editor (crown), confirm reps + difficulty, rest ring + haptic, exercise queue, actions (busy, later, skip, add set, pause, end), "done for today", tile, ongoing activity, offline logging.
- **Sync**: start on one device and continue/end on the other; offline watch logging merges to identical event logs; release-build latency ≈ 2.2–2.5 s in both directions (DataItems + direct message fast path).
- **Accounts & cloud (0.4.0)**: email sign-up/sign-in (Firebase Auth), one database per account, adoption of pre-account data, two-way Firestore backup with restore on a new phone, sign out / switch / delete account, local-account mode for builds without a Firebase project — verified end to end against the Firebase Local Emulator Suite.
- **Offline-first (0.4.0)**: AI requests (chat, exercise Q&A, scans, plan reviews, feedback) queue offline and complete automatically when online; verified with airplane mode.
- **Onboarding (0.4.0)**: account → basics → AI key setup with per-provider guide, live cost estimates and an opt-out warning → plan source (gym plan, AI chat, quick questions).
- **Feedback (0.4.0)**: in-app suggestions → Firestore (original + AI implementation prompt) → `scripts/feedback_digest.py` themed digest.
- **Removed in 0.4.0**: the MCP bridge and connect CLI. (Myoza Connect returned in 0.5.0 as scoped file import/export.)
- **Release**: signed APKs in `dist/` (phone arm64, phone x86_64 for emulators, watch; same certificate). No API key is present in release builds.
- **AI cost**: measured on real calls — Economy ≈ $0.35–0.39 / month, Max ≈ $1.70 / month (see docs/AI.md).

## Not verified yet (see docs/BLOCKERS.md)
- Real sensor behaviour (HR quality, accelerometer rep accuracy, haptics) during a real session on the Galaxy Watch Ultra.
- Samsung Health → Health Connect data over several days on the S24 Ultra.
- Real store purchases (no developer accounts yet; SANDBOX purchases only).
- Google sign-in in production (code ready, provider not enabled).

## Next
- Human review of machine-translated strings (8 languages).
- Store release preparation per docs/STORE.md.
