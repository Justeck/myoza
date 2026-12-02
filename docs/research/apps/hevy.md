# Hevy

| | |
|---|---|
| Category | Training (logger + social) |
| Version studied | 3.3.0 (Play Store, 2 Dec 2026) |
| Tier studied | Free so far; **Pro trial pending owner confirmation** |
| Platforms | Android, iOS; watch apps: Wear OS + Apple Watch (D, store listings; Wear messaging seen in logs, O) |
| Depth | Deep (in progress) |
| Profiles | P1 (metric) |
| Play listing | 4.9★, 294K reviews, 76 MB download (O) |

## Session log

**2 Dec, emulator-5554.** Note: the emulator was memory-starved, so timings are inflated and not representative.

- **Startup:** React Native app; "Bootstrapping took 24,686 ms" on the starved emulator (O, logcat).
- **Logs seen:**
  - On start it messages its Wear OS companion over the Wearable Data Layer: `/hello`, then `/user_preferences`
    (385 bytes). **O**
  - Version gating: "Minimum Version (general): 1.23.19 · Minimum Version (used for login): 2.5.8". Separate minimum
    builds for general use and for login, the same pattern as Myoza 0.5.1's `/v1/config`. **O**
  - Initialises the **Adjust** marketing-attribution SDK right after sign-in. **O** Myoza has no tracking SDKs, a
    positioning point.
- **Onboarding so far:**
  1. Welcome carousel (3 slides, product screenshots: progress chart, logging table, routines). Buttons: Sign up with
     Google / Email, Log in.
  2. Google sign-in (account picker → consent).
  3. **Public username required** (social network), with terms accepted by continuing.
  4. **Units** (weight / distance / body measurements); defaults to imperial even with an English device locale.
  5. The **notification permission** is asked on the units screen with no explanation.
  6. A **Health Connect** explainer ("so Hevy can report data about your workouts and measurements") → system
     permission sheet. **O**
- **Health Connect permissions** (O, `dumpsys package`):
  - **reads** weight and body fat;
  - **writes** exercise sessions, **heart rate**, **total calories burned**, weight and body fat.
- **Logging table** (from onboarding slide 2): columns Set · **Previous** · kg · Reps · ✓, so last time's numbers
  sit inline with each set; also a rest timer chip and Add Set / Add Exercise. **O** (marketing screenshot; to verify
  in the app)

- **Profile questions**, each on its own screen with "Your data is private and secure" (O):
  - gender;
  - birthday wheel (defaults to exactly 18 years ago);
  - weight on a horizontal ruler with a big readout (default 72.0 kg; a nice pattern);
  - height wheel (defaults to **120 cm**, about 60 scroll steps for most adults; the wheel drew empty until
    touched);
  - top goal (Build Muscle / Gain Strength / Fat Loss);
  - experience (Beginner 0–1 y / Intermediate 1–3 y / Advanced 3+ y);
  - "build my own workouts" or "be guided".
- **Guided programme setup**, with a 6-step progress bar (O):
  - frequency 1–6/week ("Recommended" badge on 5 for advanced + build muscle);
  - cardio (no / at the beginning / at the end);
  - duration (40 min / 1 h "Recommended" / 1 h 20);
  - muscle focus with anatomy thumbnails (Balanced + optional emphasis);
  - location presets with equipment descriptions (Large / Commercial / Garage gym / Home);
  - optional equipment checklist with search (dumbbell, barbell, plate, kettlebell, EZ bar, landmine, trap bar,
    benches and racks…).
  - Stopped here (session 1 ended by the usage limit).

## Ideas for Myoza so far

- **R-HC2** When saving a workout to Health Connect, also write the heart-rate samples from the watch and an
  estimated calories-burned value, so Myoza workouts look complete in Samsung Health / Google Fit (Hevy does this).
- **R-LOG1** (confirmed) Inline "Previous" column for each set.
- **R-ONB1** Ask for notification permission only when it's first needed, with a one-line reason (Hevy asks
  immediately, with no context).
- **R-ONB2** Default units from the device locale (Hevy defaults to imperial).
- **R-ONB3** Height and weight pickers that start near population medians (Hevy's height starts at 120 cm); the ruler-style weight picker is worth adopting in Myoza's own style.
- **R-EQP1** (supported) Hevy asks for gym type + equipment during onboarding to shape generated programmes.

## Still to study

- **Free tier:** home and feed, routine creation, logging a workout (tap count per set by the Liftosaur rule), rest
  timer, notifications, Previous column, plate calculator, exercise library and media, history, charts and PRs,
  measurements, export and import (CSV), settings.
- **Pro (trial):** advanced charts, unlimited routines/folders, custom exercises limits, other Pro-only items.
- **Wear OS app:** later, on the Wear emulator, run alone to save memory.
