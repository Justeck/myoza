# Myoza competitor and technology research

The persistent research system approved on 2 Dec 2026 (plan: `docs/strategy/A_FEASIBILITY_AND_RESEARCH.md`). Everything
learned lives here, so findings survive expired subscriptions, compressed conversations and interrupted sessions.

## Rules

- **Study by using the apps, never by decompiling them.** No decompiled code, copied assets, icons, illustrations or
  marketing text. Ideas, interaction patterns and measured behaviour are fair game; Myoza's versions are original.
- **Premium first.** Every app with a paid tier is studied with premium unlocked: trial if one exists, otherwise one
  paid month. Each purchase is confirmed with the owner in one line (app, price, card ending 3903) before checkout.
- **Trials never bill by accident.** Each trial is entered in [TRIALS.md](TRIALS.md) with its "cancel by" date the
  moment it starts, and cancelled as soon as the study is complete, at the latest one day before billing.
- **Research account:** burner Google account on the Play Store emulator (`emulator-5554`). Never the owner's personal
  account or phone. "Continue with Google" with the burner is approved for research apps.
- **Synthetic data only.** Test profiles below. Never the owner's real health data.
- **Evidence labels on every finding:** **O** observed (dated, screenshot) · **D** documented (link) · **I** inferred
  (method stated) · **U** unknown.
- **Research proposes, the owner decides.** Ideas go to [CANDIDATES.md](CANDIDATES.md) through the integration gate,
  then to `docs/BACKLOG.md` only after owner approval.

## Files

| File | Purpose |
|---|---|
| [TRIALS.md](TRIALS.md) | Every subscription and trial: price, start, cancel-by, cancelled |
| [FEATURE_MATRIX.md](FEATURE_MATRIX.md) | Feature × apps × Myoza, with the best reference and a recommendation |
| [CANDIDATES.md](CANDIDATES.md) | Gated improvement proposals waiting for owner approval |
| [LICENCES.md](LICENCES.md) | Licence verdict for every external repository and dataset |
| `apps/<app>.md` | One file per app (template: [apps/_TEMPLATE.md](apps/_TEMPLATE.md)) |
| `repos/<repo>.md` | One file per open-source project |
| `data/<source>.md` | Datasets (e.g. Nutrition5k meal test set) |
| `qa/research/<app>/` | Screenshots and recordings (local only, never committed) |

## Synthetic test profiles

| Id | Profile | Used for |
|---|---|---|
| P1 | 28 y, male, 180 cm, 82 kg, 3 years lifting, upper/lower 4×/week, goal: lean bulk | Progression, volume, recommendations |
| P2 | 34 y, female, 165 cm, 68 kg, beginner, 3×/week full body, goal: fat loss, vegetarian | Onboarding, nutrition targets, cycle features |
| P3 | 45 y, male, 175 cm, 95 kg, returning lifter, knee pain, goal: recomposition, lactose-free | Injury handling, substitutions, allergy filters |
| P4 | 22 y, female, 170 cm, 58 kg, advanced, PPL 6×/week, goal: strength peak | Advanced programming, deloads |

Training histories: 4 weeks of backfilled sessions per profile with controlled difficulty (RIR) sequences:
- steady progress;
- a stall;
- a bad week;
- a deload response.

Food diaries: 14 days with a controlled weight trend (flat, −0.5 kg/week, +0.3 kg/week) to probe adaptive targets.

## Depth tiers and order

See strategy A §6. In short:
- **Wave 1:** free and open source (Liftosaur, wger, Hevy, Strong, Cronometer, MyFitnessPal, OpenNutriTracker,
  Waistline, Open Food Facts, MedTimer, Loop, Mealie / Tandoor / recipe-scrapers, Samsung Health).
- **Wave 2:** premium trials one at a time (MacroFactor, Alpha Progression, RP Hypertrophy, Fitbod, photo-calorie
  apps, Gravl, Juggernaut, Boostcamp, YAZIO, Lifesum, Lose It!, meal planners, Medisafe, MyTherapy, Bearable,
  Welltory).
- **Wave 3:** brief checks.

**Wave 1 progress (2 Dec 2026):**
- **Done:** Hevy, Strong, MyFitnessPal (free tiers); Cronometer (onboarding only; its account needs a password, see the app file); Liftosaur, wger, OpenNutriTracker, Waistline, MedTimer, Loop, recipe-scrapers + ingredient-parser (code); Samsung Health (data path).
- **Left:** Mealie / Tandoor (brief), Open Food Facts app (brief), and Cronometer's diary once the owner creates its account.

Apps from Wave 1 that also have premium tiers (Hevy Pro, Strong Pro, Cronometer Gold, MyFitnessPal Premium) are
revisited with premium during Wave 2.
