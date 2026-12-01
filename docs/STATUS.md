# Myoza — build status

_Last updated 1 Dec 2026, version 0.1.0._

## Complete and verified on emulators (Medium Phone API 37 + Wear OS XL Round API 37, paired)
- **Domain core**: event-sourced session engine (Lamport-ordered, idempotent replay), deterministic double progression, readiness, rep counter, programme validator/generator, Myoza Connect parser — 38 unit tests.
- **Data**: Room v1 schema (exported, migration test), backup/restore, `.myoza` bundles, personal seed from `~/.myoza/personal-assets` — 3 instrumentation tests.
- **Phone app**: onboarding (personal setup, guided cards, AI chat), Today, review weights, guided workout (prepare, weigh-in, warm-up, lifting, Discreet Set Mode, confirm + rest, busy machine, extra sets, cycling, cooldown, sauna), local summary, AI reports (post-workout, Friday, Monday) and coach chat, programme versions + restore, Myoza Connect + MCP delivery, progress, library with 20 animated demos, body / weigh-ins / karting calculator, Health Connect, reminders, themes, 9 UI languages + separate machine-terminology language, Arabic RTL.
- **Watch app**: home/today, start workout, sets with HR and rep estimate, weight editor (crown), confirm reps + difficulty, rest ring + haptic, exercise queue, actions (busy, later, skip, add set, pause, end), "done for today", tile, ongoing activity, offline logging.
- **Sync**: start on one device and continue/end on the other; offline watch logging merges to identical event logs; release-build latency ≈ 2.2–2.5 s in both directions (DataItems + direct message fast path).
- **Release**: signed APKs `dist/Myoza-phone-0.1.0.apk` and `dist/Myoza-watch-0.1.0.apk` (same certificate), installed on both emulators and smoke-tested (seed, full cross-device workout, summary, all tabs, AI settings without a key). No API key is present in release builds.
- **AI cost**: measured on real calls — Economy ≈ $0.35–0.39 / month, Max ≈ $1.70 / month (see docs/AI.md).

## Not verifiable here (see docs/BLOCKERS.md and docs/TESTING.md › Physical device checklist)
- Real sensor behaviour (HR quality, accelerometer rep accuracy, haptics) on Galaxy Watch Ultra.
- Samsung Health → Health Connect data on the S24 Ultra.
- AI on the release build needs the owner's key entered in Settings › AI coach.

## Next ideas (not required for 0.1.0)
- Human review of the machine-translated strings (8 languages generated with the OpenAI API).
- Backend/AI proxy for a commercial release (docs/BACKEND.md).
