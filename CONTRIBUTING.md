# Contributing

Thanks for helping improve Myoza. This is a private, proprietary codebase; contributions are by invitation.

## Workflow
1. Read [AGENTS.md](AGENTS.md) — the golden rules apply to humans and AI agents alike.
2. Branch from `main` (`feature/…`, `fix/…`), keep changes focused, and open a pull request.
3. Before pushing: `./gradlew :core:domain:test assembleDebug` must pass.

## Conventions
- **Strings** live in `res/values/strings.xml`; run `python -I scripts/translate.py` to fill other languages.
- **Data**: never use destructive migrations; every schema change needs a migration and a test.
- **Workouts** change only through `SessionEvent`s via `WorkoutController`.
- **AI** is optional: every AI feature needs a local fallback and must work (queued) offline.
- **Commits**: imperative mood, explain the *why* in the body.
