# Improvement candidates (gated, awaiting owner approval)

Each candidate passes the integration gate before it is proposed. The gate checks:
- user value, with evidence;
- fit with existing flows, without creating a parallel concept;
- whether it works locally and offline;
- AI cost per active user;
- size impact;
- cross-platform portability;
- maintenance and security risk;
- commercial differentiation.

Approved items move to `docs/BACKLOG.md` with an `R-` id.

| Id | Idea | Source (evidence) | Gate verdict | Owner decision |
|---|---|---|---|---|
| R-HC1 | Derive resting HR / nightly HR trend from raw heart-rate samples when Samsung Health doesn't write RestingHeartRate/HRV | Real S24 check, 2 Dec (O) | Pass: improves readiness for all Samsung users, local, no cost | Queued in backlog |
| R-AUTH1 | Help text when Google sign-in replaces an unverified password account | Firebase docs (D) | Pass: small | Queued in backlog |
| R-IMP1 | Import workout history from Strong / Hevy / FitNotes / Liftosaur exports with local name matching (Hevy itself imports only Strong, once) | Liftosaur comparison (D); Hevy import/export screens (O) | Pending gate: high value (switching barrier), local | — |
| R-PRG1 | Extra progression types: linear with failure decrease, sum of reps, AMRAP top set | Liftosaur docs (D) | Pending gate | — |
| R-EQP1 | Per-gym equipment profile + load solver (plates, dumbbells, stacks) | Liftosaur equipmentLoadSolver (D) | Pending gate | — |
| R-TXT1 | Optional plain-text programme format (local parser) | Liftoscript (D) | Pending gate: low priority | — |
| R-LOG1 | Measure taps per set vs Strong (7); show last time's actual sets inline | Liftosaur comparison (D) | Pending: measure first | — |
| R-PRG2 | Per-parameter weekly progression rules (weight/reps/RIR/rest/sets, repeat, "only if targets met") | wger config models (D) | Pending gate: merge with R-PRG1 | — |
| R-ACH1 | Light achievements | wger trophies (D) | Pending gate: low priority | — |
| R-MED1 | Medication/supplement schedules: cycles with breaks, interval chains, weekend shift | MedTimer (D) | Pending gate | — |
| R-MED2 | Notification actions Taken/Skip/Snooze, repeat until confirmed, alarm option | MedTimer (D) | Pending gate | — |
| R-MED3 | Adherence calendar + export for a doctor | MedTimer (D) | Pending gate | — |
| R-MED4 | Stock count, running-low and expiry reminders (meds + supplements) | MedTimer (D) | Pending gate | — |
| R-HC2 | Write HR samples + calories with each workout to Health Connect | Hevy HC permissions (O) | Pending gate: high value, local | — |
| R-ONB1 | Ask notification permission in context, with a reason | Hevy onboarding (O) | Pending gate | — |
| R-ONB2 | Default units from device locale | Hevy onboarding (O) | Pending gate | — |
| R-BLE1 | Bluetooth heart-rate straps during workouts (standard HR profile) | Hevy "Wearable Sensor" (O); strategy B | Pending gate | — |
| R-SHR1 | Lightweight post-workout share card (image + copy text), private by default | Hevy completion screen (O) | Pending gate | — |
| R-LOG2 | Ghost-fill repeat sets + custom numeric keypad with ± increments | Hevy logger (O) | Pending gate: compare with Myoza guided flow | — |
| R-SRC1 | "Sources & References" screen for every formula and dataset | OpenNutriTracker (D) | Pending gate: cheap, trust | — |
| R-ED1 | Eating-disorder-aware content note on fasting / big deficits, "Not for me" option | OpenNutriTracker (D) | Pending gate: safety | — |
| R-DATA1 | German BLS food table (CC BY 4.0) alongside USDA/CoFID | OpenNutriTracker (D) | Pending gate: verify licence/version | — |
| R-MEAL1 | Per-meal target presets (OMAD, two-meal, five-small, custom) | OpenNutriTracker (D) | Pending gate | — |
| R-ENC1 | Encrypt local health database at rest (SQLCipher + Keystore) | OpenNutriTracker (D) | Pending gate: size/perf check | — |
| R-NB1 | Non-binary calorie estimation option; R-KJ1 kJ display | OpenNutriTracker (D) | Pending gate | — |
| R-ING1 | ingredient-parser (MIT) in the recipe-pack pipeline for deterministic ingredient parsing | Test 7/7 correct (O) | Pending gate: measure vs current | — |
| R-LOG3 | Next on last field completes the set and starts rest; keypad/watch becomes rest controls | Strong (O) | Pending gate | — |
| R-TPL1 | "Save as template" after ad-hoc workouts; "update template?" when a session deviated | Strong (O) | Pending gate | — |
| R-PLT1 | Available bars/plates + plate calculator (merge with R-EQP1) | Strong (O), Liftosaur (D) | Pending gate | — |
| R-1RM1 | Selectable e1RM formula | Strong (O) | Pending gate: low | — |
| R-ONB4 | "Just log a workout" zero-question start; profile questions later, in context | Strong (O) vs Hevy (O) | Pending gate | — |
| R-GOAL1 | Goal-rate picker (% body weight/week, capped) with live tiered supportive review + forecast date | Cronometer onboarding (O) | Pending gate | — |
| R-ACT1 | Activity-level cards with concrete examples + "custom fixed burn"; later replaced by adaptive TDEE | Cronometer onboarding (O) | Pending gate: low cost | — |
| R-PRG3 | Pregnancy / breastfeeding profile states adjusting targets and pausing deficits | Cronometer onboarding (O) | Pending gate: needs clinical source review | — |
| R-HC3 | Read more Health Connect types (BP, glucose, respiratory rate, body temperature, hydration) | Cronometer HC permissions (O) | Pending gate | — |
| R-GLP1 | GLP-1 medication mode: protein floor, fibre/hydration nudges, muscle-preservation emphasis, no aggressive deficits, injection logging via medications | MyFitnessPal onboarding (O) | Pending gate: needs clinical source review | — |
| R-ONB5 | Optional "what got in the way before?" question that shapes coach tips | MyFitnessPal onboarding (O) | Pending gate: low | — |
| R-PRO1 | Protein default from goal and body weight (g/kg), not a fixed % split, with the reason shown | MyFitnessPal defaults 99 g for a muscle goal (O) | Pending gate: check current Myoza targets | — |
| R-INT1 | Partner integrations (Garmin, Withings, Strava) through Health Connect first | MyFitnessPal Apps & Devices (O) | Pending gate | — |
| R-VOX1 | Voice food logging (dictation input only; no voice prompts) | MyFitnessPal Premium (O) | Needs owner decision (rule 6 scope) | — |
| R-BANK1 | Optional weekly calorie budget re-spreading over/under eating across remaining days, with a safe floor | Waistline code (D) | Pending gate | — |
| R-GOAL2 | Training/rest-day targets + floor-type targets (protein, fibre) | Waistline code (D) | Pending gate: check existing day-type logic | — |
| R-ARC1 | Diary entries stay correct after food edits/deletes (snapshot or version) | Waistline FAQ (D) | Verify Myoza first | — |
| R-HAB1 | Forgiving consistency score (EMA, frequency-aware) instead of resetting streaks | Loop Habit Tracker (D) vs MFP streak (O) | Pending gate | — |
| R-HAB2 | Done / snooze / skip actions on reminder notifications | Loop Habit Tracker (D) | Verify Myoza first | — |
