# Myoza — build status

_Last updated 1 Dec 2026, version 0.4.0._

## Complete and verified on emulators (Medium Phone API 37 + Wear OS XL Round API 37, paired)
- **Domain core**: event-sourced session engine (Lamport-ordered, idempotent replay), deterministic double progression, readiness, rep counter, programme validator/generator, model-discovery rules — 44 unit tests.
- **Data**: Room v1 schema (exported, migration test), backup/restore, `.myoza` bundles, personal seed from `~/.myoza/personal-assets` — 3 instrumentation tests.
- **Phone app**: onboarding (personal setup, guided cards, AI chat), Today, review weights, guided workout (prepare, weigh-in, warm-up, lifting, Discreet Set Mode, confirm + rest, busy machine, extra sets, cycling, cooldown, sauna), local summary, AI reports (post-workout, Friday, Monday) and coach chat, programme versions + restore, gym-plan (scheda) import with critique/improvement/chat, progress, library with 20 animated demos, body / weigh-ins / goal-based weight limit (karting, fight, rowing…), on-device progress-photo alignment, machine & scale photo scan, Health Connect, reminders, themes, 9 UI languages + separate machine-terminology language, Arabic RTL.
- **Watch app**: home/today, start workout, sets with HR and rep estimate, weight editor (crown), confirm reps + difficulty, rest ring + haptic, exercise queue, actions (busy, later, skip, add set, pause, end), "done for today", tile, ongoing activity, offline logging.
- **Sync**: start on one device and continue/end on the other; offline watch logging merges to identical event logs; release-build latency ≈ 2.2–2.5 s in both directions (DataItems + direct message fast path).
- **Accounts & cloud (0.4.0)**: email sign-up/sign-in (Firebase Auth), one database per account, adoption of pre-account data, two-way Firestore backup with restore on a new phone, sign out / switch / delete account, local-account mode for builds without a Firebase project — verified end to end against the Firebase Local Emulator Suite.
- **Offline-first (0.4.0)**: AI requests (chat, exercise Q&A, scans, plan reviews, feedback) queue offline and complete automatically when online; verified with airplane mode.
- **Onboarding (0.4.0)**: account → basics → AI key setup with per-provider guide, live cost estimates and an opt-out warning → plan source (gym plan, AI chat, quick questions).
- **Feedback (0.4.0)**: in-app suggestions → Firestore (original + AI implementation prompt) → `scripts/feedback_digest.py` themed digest.
- **Removed**: Myoza Connect, the MCP bridge and the connect CLI (replaced by gym-plan import and feedback).
- **Release**: signed APKs in `dist/` (phone arm64, phone x86_64 for emulators, watch; same certificate). No API key is present in release builds.
- **AI cost**: measured on real calls — Economy ≈ $0.35–0.39 / month, Max ≈ $1.70 / month (see docs/AI.md).

## Not verifiable here (see docs/BLOCKERS.md and docs/TESTING.md › Physical device checklist)
- Real sensor behaviour (HR quality, accelerometer rep accuracy, haptics) on Galaxy Watch Ultra.
- Samsung Health → Health Connect data on the S24 Ultra.
- AI on the release build needs the owner's key entered in Settings › AI coach.
- Cloud accounts on release builds need the owner's Firebase project (docs/BACKEND.md › Setting up the real project); until then release builds use local accounts.

## Next ideas (not required for 0.1.0)
- Human review of the machine-translated strings (8 languages generated with the OpenAI API).
- Backend/AI proxy for a commercial release (docs/BACKEND.md).
