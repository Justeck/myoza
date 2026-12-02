# Cronometer

| | |
|---|---|
| Category | Nutrition (micronutrient-focused tracker) |
| Version studied | 4.60.6 b4176-a (`com.cronometer.android.gold`, Play Store, 2 Dec 2026) |
| Tier studied | Onboarding only (O). **Diary, micronutrients and paywall not reached:** sign-up needs an email + password, and there is no Google sign-in (O). An account must be created by the owner (burner email) before the next session |
| Platforms | Android, iOS, web (D) |
| Profiles | P1 (male, 1 Jan 1997, 180 cm, 82 kg, goal 78 kg) |

## Health Connect (O, `dumpsys package`)

- Asks to **read 20+ types** (activity, body, vitals, sleep) and **writes** nutrition, hydration and body measurements.
- Wider than Myoza's current reads; see R-HC3.

## Onboarding (O)

The order is Welcome → SIGN UP → 7-step wizard. The profile comes first and the account comes last.

1. **Set Your Profile:**
   - sex: Male / Female / **Pregnant / Breastfeeding**, with a note on choosing for transgender users;
   - birthday wheel (defaults to 1 Jan 1980);
   - height wheel (**defaults to 5'11" in inches**; switching to cm converts it to 180);
   - weight dialog with Pounds / Kilograms / Stone and a typed value (defaults to 150 lb).
2. **Set an Activity Level:** a 6-dot stepper. Each card has a description and an **"Example:"** line.
   - **No Activity:** "Health professionals monitoring comatose patients…"
   - **Sedentary** (default).
   - **Lightly Active:** 1–3 days a week.
   - **Moderately Active:** 3–5 days a week.
   - **Very Active.**
   - **Custom:** a fixed daily kcal burned from exercise.
3. **Set a Weight Goal:** a single kg field, which can be skipped.
4. **Set a Goal Rate:**
   - −/+ stepper in **0.125 kg/week steps**, from a default of 0.125 up to a cap of 1 kg/week.
   - A **"Goal Rate Review"** card changes with the rate:
     - **≤0.5 kg:** ✓ "often easier to maintain… without needing to push or restrict further";
     - **0.625 kg:** ✓ "larger difference… harder to maintain… paying attention to recovery";
     - **≥0.75 kg:** ⚠ "very large gap… lower energy, increased hunger, more difficulty recovering".
   - The wording is supportive, not alarmist.
5. **Goal Overview:** weight goal, **goal forecast date** (27 Jan 2027 for −4 kg at 0.5 kg/week), and an **energy target of 2,158 kcal** ("550 calories less than your Baseline Expenditure").
   - This matches **Mifflin-St Jeor × 1.5** for Moderately Active (BMR 1,805 → 2,708) minus 7,700 kcal/kg × 0.5 / 7 (my calculation, I).
6. **Account Details:** first name, email, password, confirm password. **No social sign-in anywhere** (the Log In screen is email + password too).
7. Not reached.

## Free vs Gold (D, third-party pages; to verify in-app)

- **Free:**
  - full diary with 80+ nutrients (USDA / NCCDB);
  - barcode scanning;
  - custom foods and recipes;
  - device sync;
  - ads.
- **Gold:**
  - no ads;
  - custom charts;
  - "Oracle" food suggestions for missing nutrients;
  - custom biometrics;
  - other convenience features.
- **Price:** sources conflict, roughly $50–60 a year or $8.49–10.99 a month (USD).
- **Trial:** reportedly given **by emailing support**, not offered in the store (to verify).
- **Sources:**
  - [nutrola.app — cost 2026](https://nutrola.app/en/blog/how-much-does-cronometer-cost-now-2026)
  - [nutriscan.app — pricing 2026](https://nutriscan.app/en/blog/posts/cronometer-pricing-2026-basic-vs-gold-vs-pro-b28e621201)
  - [cronometer.com/gold](https://cronometer.com/gold)
- Both third-party sites are competitor blogs, so treat them with caution.

## Verdict (onboarding)

What Cronometer does well:
- a short, transparent wizard;
- an energy target explained as a deficit from baseline;
- a forecast date;
- the best goal-rate feedback seen so far;
- pregnancy and breastfeeding as first-class profile states;
- concrete examples on every activity level.

Its weaknesses:
- **imperial defaults** despite a metric locale (the same as Hevy and Strong);
- an email + password account wall before the app is usable, with no social sign-in;
- the rate is in absolute kg rather than % of body weight, so 1 kg/week is offered to everyone.

## Ideas for Myoza (→ CANDIDATES.md)

- **R-GOAL1** Goal-rate picker with a live, tiered, supportive review and a forecast date. Base it on **% of body weight per week** (better than Cronometer's absolute kg), cap it, and link to R-ED1's wording.
- **R-ACT1** Activity-level cards with a concrete "Example" line, plus a "Custom fixed burn" option. Myoza's watch and Health Connect data can later replace the guess (adaptive TDEE).
- **R-PRG3** Pregnancy / breastfeeding profile states that adjust energy and micronutrient targets and pause deficit goals. Needs a clinical source review before any implementation.
- **R-HC3** Read more Health Connect types (blood pressure, glucose, respiratory rate, body temperature, hydration) for readiness and nutrition context. Optionally write hydration.
- Confirms **R-ONB2** (units from locale): three of three studied apps default to imperial.

## Still to study (needs an owner-created account, burner email)

- Diary: search, barcode, serving units, logging taps.
- Micronutrient dashboard and targets.
- Fasting, biometrics, Health Connect import.
- Settings, export, in-app paywall and real prices.
