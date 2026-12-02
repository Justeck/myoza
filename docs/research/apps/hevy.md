# Hevy

| | |
|---|---|
| Category | Training (logger + social) |
| Version studied | 3.3.0 (Play Store, 2 Dec 2026) |
| Tier studied | Free (complete). **Pro: no free trial on Play (O); one paid month (€3.49) needs owner confirmation** |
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

- **End of onboarding** (O):
  - "Your Personalized Program" summary (goal, equipment, level, workouts/week tiles; Training Strategy: progressive
    overload, progress report, trainer tips).
  - "Science-Backed Training" chart: With/Without Hevy Trainer curves **without axes or data**.
  - **Paywall:**
    - Hevy Pro **€3.49/month · €26.49/year ("Save 33%", preselected) · €79.99 lifetime**, **no free trial**.
    - Pro list: Hevy Trainer (programme **with progression**), unlimited routines, unlimited graph history, unlimited
      custom exercises, advanced statistics (muscle heat map), all body measurements, warm-up calculator, "support
      our small team".
  - "Not now" leads to an **"Are you sure?"** screen; it confirms **progressive overload is Pro-only**.
  - Marketing email opt-in → contact sync → "How did you hear about Hevy?" (Instagram, YouTube, **ChatGPT or AI
    Search**, Google, App Store, TikTok, Strava, friends, influencer) → 4-page tutorial.
  - **About 25 screens** from welcome to the app.

**Logging (free tier, O).** Main tab "Workout": Start Empty Workout · New Routine · Explore Routines · "How to get
started". Tabs: Home (social feed + Suggested Athletes) · Workout · Profile.

- **Taps for a first set** in an empty workout (Bench Press 60 kg × 8, Liftosaur's rule): **9**. Start Empty →
  Add Exercise → pick from "Popular Exercises" → "Add 1 exercise" → kg → 60 → reps → 8 → ✓.
- **Next set: 2 taps.** "Add Set" ghost-fills the previous set's values (grey placeholders), and ✓ accepts them.
- **Workout header:** live duration, volume (updates on ✓), set count, and a front/back body figure that highlights
  trained muscles.
- **Custom number pad** with − / + increment keys and a big green ✓.
- **Exercise card:**
  - rest timer per exercise, **off by default**, set on a wheel in 5 s steps;
  - Note;
  - ⋮ menu;
  - table Set · Previous · kg · Reps · ✓;
  - completed rows turn green.
- **Rest:** a slim bar pinned at the bottom (progress line, −15 · countdown · +15 · Skip), non-blocking. A sound
  plays at the end.
  - The ongoing foreground notification is silent and showed **"No exercise selected"** during an active exercise
    (weak or buggy).
- **Finish → Save Workout:**
  - title, description with @friend tags, photo/video;
  - **editable date/time** (backdating);
  - gym;
  - **Visibility: Everyone by default**;
  - "Sync With Health Connect".
- **Completion:** confetti "Nice work! This is your 1st workout", an auto title ("Afternoon workout 💪"), and a share
  card (5 styles). Share to Instagram Stories / More / Copy Text / Download / **"Send to AI"**.
- **Profile:**
  - followers/following; "Your profile is 80% finished";
  - weekly bar chart (Duration / Volume / Reps, last 3 months);
  - dashboard: Statistics · Exercises · Measures · Calendar; workout list.
- **Settings:** Account · Manage Subscription · Notifications · Workouts · Privacy & Social · Units · Language ·
  **Integrations** · Theme · **Export & Import Data** · Guides.
- **Integrations:**
  - **Health Connect:** log workouts; read/update measurements, heart rate, calories.
  - **Strava:** posts workouts to the Strava feed (export only).
  - **Claude:** "Hevy Connector for Claude" to create programmes, analyse training and save routines.
  - **Wearable Sensor:** one BLE heart-rate sensor during workouts.
- **Import:** only from the **Strong CSV**, **once**, with a revert option.
- **Export:** CSV for workouts and for measurements; "Exported data can not be imported back into Hevy".
  - Columns as documented by third-party importers: `title, start_time, end_time, description, exercise_title,
    superset_id, exercise_notes, set_index, set_type, weight_kg, reps, distance_km, duration_seconds, rpe` (**D**,
    to verify against a real export).

## Verdict (free tier)

Hevy's core logger is very fast and polished:
- 2 taps per repeat set;
- inline Previous;
- ghost values;
- custom keypad;
- non-blocking rest bar.

Its weaknesses:
- automatic progression, coaching, unlimited history and measurements are paywalled;
- public-by-default social posts;
- ad attribution SDK;
- long onboarding;
- weak notification;
- no built-in coach (it sends workouts out to third-party AIs instead).

**Myoza's advantages:**
- free progression and coach;
- private by default;
- watch-first guided flow;
- nutrition and recovery in the same app.

**Gaps to close:**
- R-LOG1: inline previous and ghost-filled repeat sets;
- R-IMP1: Strong and Hevy CSV import;
- R-HC2: heart rate and calories to Health Connect;
- R-BLE1: Bluetooth heart-rate straps;
- a lightweight share card;
- R-ONB: a short onboarding with contextual permissions.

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

- **Free tier:** routine creation, exercise ⋮ menu (replace, superset, reorder), set types (warm-up / drop / failure),
  plate calculator, exercise detail and media, Statistics / Calendar / Measures, Previous column populated (needs a
  second workout).
- **Pro (one paid month, €3.49, after owner confirmation):** Hevy Trainer programme and progression, advanced
  statistics, measurements, warm-up calculator.
- **Wear OS app:** later, on the Wear emulator, run alone to save memory.
