# MyFitnessPal

| | |
|---|---|
| Category | Nutrition (calorie counter, the market leader) |
| Version studied | 26.47.0-51732 (Play Store, 2 Dec 2026) |
| Tier studied | Free (onboarding, logging, progress, goals, settings). **Premium: 7-day free trial (O)**; needs owner OK |
| Platforms | Android, iOS, web; Wear OS and Apple Watch per store listings (D) |
| Play listing | 4.3★, 2M reviews, 28 MB, 100M+ downloads, "Contains ads · In-app purchases" (O) |
| Profiles | P1 (male, 29, Germany, 180 cm, 82 kg → 78 kg), signed in with Google (burner account) |

## Onboarding (O): about 20 screens, a "coach" tone

- **Welcome:** a 3-slide carousel → **Sign Up For Free** / Log In.
  - The sign-up chooser has **Continue** (email) or **Continue with Google**.
  - The email path ends with email + password (10 characters minimum); the Google path ends with a pre-filled email.
- **Questions and interstitials:**
  1. Preferred first name. It is used in later copy ("Hey, Test 👋").
  2. **Goals:** up to three of Lose / Maintain / Gain weight, Gain muscle, Modify my diet, Plan meals, Manage stress, Stay active.
  3. Interstitial: "OK, real talk: Losing weight isn't always easy". It shows a **wavy weight curve with an uncertainty band**, an honest picture of fluctuation.
  4. **"Barriers to losing weight"** (multi-select: time, hard regimen, variety, stress, social events, cravings, lack of progress, taste…).
     - The next interstitial **mirrors the chosen barrier** ("We get it, Test. A busy lifestyle…").
  5. **"Are you taking GLP-1 medications like Ozempic, Mounjaro, Wegovy, Zepbound?"**
     - Options: Yes / prescribed, not started / getting a prescription / No / prefer not to say.
  6. **Health habits:** chips with "Recommended for you" (eat more protein, track macros, plan meals, track calories, meal prep, eat more fibre), then "More healthy habits".
  7. How often do you plan meals? → "You're a steady planner" → **"Do you want us to help you build weekly meal plans?"**
  8. **Baseline activity:** "Not including workouts — we count that separately".
     - Four levels with job examples: bank teller, teacher, postal carrier, bike messenger.
  9. Sex for calorie needs ("Which one should I choose?" help), **age as a number**, country (searchable list, US pinned).
  10. Height / weight / goal weight.
      - **Defaults to ft/in and lb even after choosing Germany** (O); each field has a unit toggle.
      - "It's OK to estimate."
      - Goal weight "doesn't affect your daily calorie goal".
  11. Create account: terms checkbox.
- **Consents:**
  - **Data Consents (GDPR):** "Sensitive Data Processing" and **"Transfer Outside of Country/Region"** (data to the US, "US laws may be less protective"). **Both are required** to create an account.
  - Then a **"Manage your choices" CMP: 257 ad vendors**, with Reject all / Accept all / Customise. I chose **Reject all**.
- **Result:**
  - "Congratulations, Test! Your daily net goal is **1,980 Calories**".
  - Reminders and marketing opt-ins, **both unticked by default**.
  - **"How we make recommendations"**: a web page with **cited sources per feature** (IOM DRIs, Dietary Guidelines, FDA labelling, ISSN position stand for the "high protein" preset…). This confirms **R-SRC1**.
- **The weekly rate is never asked:** Goals later shows "Lose 0.5 kg per week" chosen silently (O).
  - Implied maintenance is about 2,530 kcal (I).
  - Default macros are **50/30/20** C/F/P: 248 / 66 / **99 g protein**, which is 1.2 g/kg for a user who picked "gain muscle" and "eat more protein" (O; my calculation).
- **Paywall right after onboarding:**
  - "Stay on it with tools…": barcode, voice, photo.
  - "Your first week is free":
    - **Annual €49.99 (€4.17/mo, "Save 58%", preselected)**;
    - **Monthly €9.99**;
    - 7-day trial.
  - Closable with ✕.

## Free tier (O)

- **Today:**
  - week strip with check marks;
  - **streak flame**;
  - Calories card (goal / left);
  - macro bars (switchable);
  - **banner ad** ("Get ad-free tracking in Premium");
  - meal cards (Breakfast / Lunch / Dinner / Snacks) with a Log button.
- Tabs: Today · Progress · (+).
- **The + sheet** has Log Food, Barcode Scan, Voice Log, Meal Scan, Water, Weight, Exercise. **Barcode, Voice and Meal Scan open the Premium paywall** ("Try them for free" / "No thanks").
- **Logging a banana from +:** + → Log Food → type → search → tap result → **meal must be chosen** (red "Select a Meal") → Breakfast → ✓.
  - That is 7 taps plus typing; there are fewer when started from a meal card.
  - Tooltips coach each step ("Be specific", "Tap a food name", "Edit quantity and serving size").
  - The food screen shows a **video ad**.
- **Search quality:**
  - Results come from a **crowdsourced database with many duplicates**: "banana" gives 79–133 kcal per entry, including a Portuguese entry.
  - A green "verified" badge and an **"Only verified" filter** help.
  - Suggestions are localised (Magerquark).
- **Progress:**
  - Overview (7-day calories, weight start / current / change, macros);
  - tabs Calories / Nutrients / Macros / Steps;
  - **Nutrients week view, free:** about 19 nutrients (protein … cholesterol, sodium, potassium, vitamins A/C, calcium, iron) with average / goal / left;
  - Weekly Digest report;
  - an export icon.
  - Dates show as **US "12/2"** even with Germany selected.
- **More menu:**
  - Try Premium;
  - Intermittent Fasting;
  - **Sleep**;
  - **Glucose**;
  - Recipe Discovery;
  - My Weekly Report (new);
  - **Workout Routines**;
  - Goals, Nutrition, Recipes / Meals / Foods;
  - **Apps & Devices** (Health Connect, Google Health, Garmin, Samsung Health, Strava, Withings, MapMy…);
  - Steps, Community, Learn, Reminders, Friends, Messages, Privacy, Settings, Help, Sync.
- **Goals:**
  - weights, weekly goal, activity;
  - calorie and macro goals (free, by default or by day);
  - **Premium:** calorie goals by meal, macros by meal in grams or %, and the **exercise-calorie adjustment** setting;
  - fitness goals (workouts per week, minutes per workout).
- **Settings:**
  - Account: Edit Profile, Goals, Apps, **Delete Account**, Change Password, Log Out;
  - Appearance, Diary Settings, Start of the Week, Reminders, Privacy, Steps, Push Notifications;
  - no data export in the free settings ("Download progress reports" is listed as Premium).
- **Health Connect (O, `dumpsys package`):**
  - reads blood glucose, exercise, sleep, steps and total calories burned;
  - writes exercise, hydration, **nutrition**, total calories burned and weight.

## Premium (O, plan screen)

Premium includes:
- ad-free;
- barcode + multi-day logging;
- meal scan + voice logging;
- custom goals (flexible calorie / macro);
- intermittent fasting;
- "Train with confidence": workouts and movement guides;
- downloadable progress reports for a coach or doctor;
- priority support.

The free plan keeps food and fitness logging, progress tracking and nutrition insights. A 7-day trial is offered on both plans.

## Verdict

MyFitnessPal wins on:
- reach;
- partner integrations;
- habit and coaching copy;
- cited recommendations;
- GLP-1 awareness.

Its weaknesses:
- **the basics are paywalled** (barcode, which Myoza has free);
- **ads in the diary and food screens**;
- a noisy crowdsourced database;
- imperial units and US dates for a German user;
- a mandatory US data-transfer consent;
- low default protein;
- a weekly rate chosen silently.

**Myoza's advantages:**
- free barcode and label photos;
- verified foods (USDA / CoFID / OFF);
- EU-hosted data;
- no ads;
- one coach across training and food.

## Ideas for Myoza (→ CANDIDATES.md)

- **R-GLP1** GLP-1 medication mode:
  - a protein floor;
  - fibre and hydration nudges;
  - smaller-meal suggestions;
  - muscle-preservation emphasis in training;
  - no aggressive deficit maths;
  - injection-day logging through the existing medications module.
  - Ask about it optionally, in the "health" part of onboarding.
- **R-ONB5** Barrier question ("what got in the way before?") whose answer shapes the coach's tips and is mirrored back once. Short, optional.
- **R-PRO1** Default protein from goal and body weight (1.6–2.2 g/kg for muscle goals) instead of a fixed % split; show why.
- **R-INT1** Partner list (Garmin, Withings, Strava) through Health Connect first, direct APIs only where HC lacks the data.
- **R-VOX1** Voice food logging (speech → foods → engine numbers), **input only**: rule 6 forbids voice *prompts*, not dictation. Needs an owner decision.
- Confirms **R-SRC1** (cited sources page), **R-ONB2** (locale units: now four of four apps get it wrong) and **R-GOAL1** (ask the rate and show it, don't pick it silently).
