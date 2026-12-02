# Strong

| | |
|---|---|
| Category | Training (logger) |
| Version studied | v6.3 (Play Store, 2 Dec 2026) |
| Tier studied | Free (complete). **PRO monthly has a 1-month free trial (O)**; needs owner OK |
| Platforms | Android, iOS; watch: Apple Watch + Wear OS per store listings (D) |
| Play listing | 4.2★, 42K reviews, **11 MB** (O). Native app: fast cold start (O, versus Hevy's 24 s React Native bootstrap on the same starved emulator) |
| Profiles | P1 (left on imperial defaults to observe them) |

## Onboarding (O)

- Welcome → Continue with Google / Facebook / Apple, or Register / Log in.
- After sign-in: **straight to the Workout tab**. No profile questions, no paywall, no permission prompts.
- Hints appear in context ("Tap to begin a workout", "Tap to add exercises", "Tap to enter data for your first set").
- Notification permission is asked **when the first workout starts** (contextual).
- Downside: **units default to lb / mi / in** and there is no prompt to change them.

## Logging (O)

- Tabs: Profile · History · Workout (+) · Exercises · Measure. The Workout tab has Start an empty workout, My
  Templates (drag to organise, folders) and 5 Example Templates (Strong 5x5 A/B, Legs, Back and Biceps…).
- **Taps for a first set** (Bench Press 60 × 8, Liftosaur's rule): **9**. Start empty → Add exercise → pick
  (alphabetical list with illustrations) → ✓ → weight → 60 → **NEXT** → 8 → **NEXT**, which **completes the set** and
  starts the rest. Liftosaur's comparison counted 7 (different start point).
- **Custom keypad:** − / + increments, plate key, **RPE key** on the reps field, NEXT.
- **Default rest 2:00 built in** ("ADD SET (2:00)"; a rest line under every set). After completion, the **rest bar
  sits inline under that set** and the **keypad turns into rest controls** (Pause, Reset, Skip, −/+).
- Finish → "Finish workout?" → "Congratulations! That's workout 1!" (stars) → **"Save as template?"**, which turns an
  ad-hoc session into a reusable template.

## Free vs PRO (O)

- Free: unlimited logging and history, a template limit (3 per Liftosaur's comparison, D). Dashboard charts are
  **locked** ("Charts, Analytics and Insights").
- PRO (store page): unlimited templates, charts / analytics / insights, body-part measurements, "tools to speed up
  your workout".
- **Prices:**
  - **Monthly €5.49 (includes a 1-month free trial)**.
  - Yearly €32.99 (**preselected**, "Most popular – Save 50%", **no trial**).
  - Forever €99.99.

  The trial sits on the non-default option.

## Settings (O): the most configurable logger so far

- **Workout:** sound effects, lock completed sets, delete-set confirmation, **Previous set = any workout / same
  template**, handle incomplete sets (ask every time), **available bars and plates** (plate calculator).
- **Rest timer:** simple timers, default values, increment 30 s, vibrate on completion, auto full screen,
  **auto-start**, sound (e.g. "Boxing bell"), update rest timers for all templates.
- **Units and localisation:** language, body weight, weight, distance, size units, first weekday.
- **Advanced:** prevent screen sleep, start history from, **"Show Update Template" prompt when a workout differs from
  its template**, **xRM formula (Hybrid)**.
- **Other services:** Health Connect.
- **Data:** **Import CSV**, export data, export measurements (cannot be imported back). Contact: knowledge base,
  feature request.

## Verdict

Strong is the purest fast logger:
- zero-question start;
- contextual hints and permissions;
- one-key set completion with auto rest;
- a keypad that becomes the rest control;
- deep but tidy settings.

Its weaknesses:
- imperial defaults;
- charts locked behind PRO;
- no coaching or progression;
- a dated visual style.

## Ideas for Myoza (→ CANDIDATES.md)

- **R-LOG3** One-key completion: pressing Next on the last field completes the set and starts the rest. The keypad
  (or watch) turns into rest controls.
- **R-TPL1** "Save as template" after an ad-hoc workout, and "update template?" when a session deviated (Myoza has
  programme versions; this is the lightweight version for free-form users).
- **R-PLT1** Available bars and plates + plate calculator (merges with R-EQP1).
- **R-1RM1** Selectable e1RM formula (Epley / Brzycki / hybrid) shown in stats.
- **R-ONB4** Zero-question start option: start logging immediately, ask profile questions later and in context
  (Myoza's guided onboarding stays the default; offer "Just log a workout").
