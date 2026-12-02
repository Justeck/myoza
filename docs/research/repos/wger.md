# wger (open source)

| | |
|---|---|
| Repos | github.com/wger-project/wger (Django server) · github.com/wger-project/flutter (Android/iOS app) — studied 2 Dec 2026 |
| Licence | **AGPL-3.0 (code): study only**. The exercise images carry their own per-image licence fields (`license_id`, author); the exercise wiki content is community-contributed. Verify before any data reuse |
| Stack | Django + REST API; Flutter app (Android, iOS, F-Droid, Flathub); self-hostable via Docker; Weblate translations |
| Depth | Focused (docs + models), Wave 1 |

## What it does well (D)

- **Routine model:** routine → days → slots → slot entries (supersets via slots).
- **Progression rules per parameter, per iteration (week):**
  - Separate configs for weight, reps, RIR, rest and number of sets (`manager/models/*_config.py`).
  - Each rule has an operation (add / subtract / replace), a step (absolute or %) and a `repeat` flag ("+2.5 kg
    every week" is set once).
  - Requirements, for example "only if all planned reps were done" (`ConfigRequirements`).
- **Data:** nutrition plans with Open Food Facts; body weight and custom measurements; progress gallery; trophies
  (gamification); gym management (multi-user); REST API for integrations.
- **Community:** exercise wiki where users contribute exercises, with per-image licence metadata. Weblate for
  translations.

## Weaknesses (I)

- Server-centric: the app needs a wger server (public wger.de or self-hosted). Weak offline story compared with
  Myoza's local-first design.
- Generic UI; progression rules are powerful but abstract for non-technical users.

## Ideas for Myoza

- **R-PRG2** Per-parameter progression rules for programmes: weekly changes to weight, reps, RIR, rest or sets, with
  repeat and "only if targets met". Combines with R-PRG1 into one "progression rules" editor. Advanced users only;
  defaults stay automatic.
- **R-ACH1** (low) Light achievements and trophies? Only if the gate supports it; Myoza avoids gamification noise.
- Licence note: per-image licence metadata is a good pattern for Myoza's contribution pipeline (store licence and
  author per submitted media).
