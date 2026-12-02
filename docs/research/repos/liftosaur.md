# Liftosaur (open source)

| | |
|---|---|
| Repo | github.com/astashov/liftosaur (studied 2 Dec 2026, shallow clone) |
| Licence | **AGPL-3.0: study only**, no code reuse |
| Stack | React Native (iOS/Android) + web; TypeScript; Cloudflare/AWS lambdas; Apple Watch app; Health Connect permission rationale on Android |
| Depth | Focused (docs + models), Wave 1 |

## What it does well (D = from its docs/code)

- **Programmes as text ("Liftoscript"):** `Bench Press / 3x8-12 @8 / progress: dp(5lb, 8, 12)`. Weeks and days
  are `# Week` / `## Day`. Features:
  - reuse another exercise's scheme (`...Squat`);
  - labels for the same exercise at two rep ranges;
  - AMRAP (`5+`), "ask me the weight" (`100lb+`), RPE logging (`@8+`);
  - per-set rest timers (myo-reps), supersets, warm-ups per week;
  - deload weeks with `progress: none`. **D**
- **Built-in progressions:**
  - `lp(inc, attempts, current, dec, failAttempts)`: linear, with an optional decrease after N failures.
  - `dp(inc, min, max)`: double progression.
  - `sum(threshold, inc)`: sum of reps.
  - Fully custom scripts.
  - Progression is defined once per exercise for the whole programme. **D**
- **Weights from RPE/%1RM tables:** `3x12 @8` gives about 60% of 1RM. **D**
- **Equipment load solver:** rounds every prescribed weight to what the user's gym can actually load (plates per side,
  dumbbell sets, machines) per gym. `src/models/equipmentLoadSolver.ts`, about 850 lines. **D**
- **Positioning:** no account needed, nothing limited on the free tier, import and export. Its own comparison of 12
  loggers (Nov 2026, `docs/compare/simple-workout-log-apps.md`; competitor-authored, so possibly biased) lists what
  lifters ask for most:
  1. a free tier that is enough;
  2. last time's numbers on screen;
  3. few taps per set (Strong: 7 for a new set; Liftosaur 12, Hevy 11);
  4. export and import of history to switch apps;
  5. a watch app.

## Weaknesses

- Text programming is powerful but intimidating for beginners. Liftosaur itself says it's "more than you need" for
  people who only want a log. **D**
- 12 taps for a new set in an empty workout; it's built around programmes. **D**

## How Myoza compares (first pass)

| Ask | Myoza today |
|---|---|
| Free tier enough | ✅ Everything local is free, with no routine limits |
| Last time on screen | 🟡 Targets come pre-filled from progression; to verify that last session's actual numbers are visible next to each set |
| Few taps | 🟡 To be measured with the same rule (each tap = 1, typing a number = 1) |
| Import / export | 🟡 Export and Myoza files exist. **No import of Strong/Hevy/FitNotes history** (main switching barrier) |
| Watch | ✅ Wear OS (Apple Watch planned) |
| Progression | ✅ Double progression + RIR adjustments. ❌ No linear-with-failure-decrease, sum-of-reps or per-exercise custom rules |
| Equipment rounding | 🟡 Increments per machine/exercise. ❌ No full per-gym plate/dumbbell solver |

## Candidate ideas (→ CANDIDATES.md)

- **R-IMP1** Import workout history from Strong, Hevy, FitNotes and Liftosaur exports (CSV/JSON), with local
  exercise-name matching (already built for plan import). Removes the main switching barrier.
- **R-PRG1** More progression types per exercise: linear with failure-based decrease, sum of reps, optional AMRAP
  top set. Local, deterministic, unit-testable.
- **R-EQP1** Per-gym equipment profile (plates, dumbbell set, machine stacks) and a load solver, so every suggested
  weight is loadable.
- **R-TXT1** Optional plain-text programme format for advanced users: a local parser, no AI, round-trips with the
  editor. Lower priority; most users prefer the visual editor and photo/AI import.
- **R-LOG1** Measure taps per set against Strong's 7, and show last time's actual sets inline (verify first).
