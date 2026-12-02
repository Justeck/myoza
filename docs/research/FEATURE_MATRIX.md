# Feature matrix

Legend:
- **Myoza:** ✅ has it (verified) · 🟡 partial / unverified · ❌ missing · — not applicable.
- **Verdict:** keep / improve / add / skip.

The "Best reference" column names the app that does it best, with a link to its file in `apps/`. Rows are filled in as
research progresses; the starting rows list Myoza's current state.

## Training

| Feature | Myoza | Best reference | Verdict | Notes |
|---|---|---|---|---|
| Set logging speed (taps per set) | ✅ | [Hevy](apps/hevy.md) (2 taps repeat set), [Strong](apps/strong.md) (one-key complete) | improve | R-LOG1–3; first set 9 taps in both |
| Guided workout flow (warm-up → sets → rest → cooldown) | ✅ | | | |
| Progression engine (double progression, RIR) | ✅ | | | |
| Auto-generated programmes | 🟡 | | | |
| Volume / fatigue management (mesocycles, deloads) | 🟡 | | | |
| Exercise library with media | ✅ | | | |
| Exercise substitution | ✅ | | | |
| Watch workout control | ✅ (Wear OS) | | | |
| Rep counting from sensors | 🟡 (unverified) | | | |
| Plate calculator / warm-up calculator | 🟡 | [Strong](apps/strong.md) | improve | R-PLT1 |
| Social / sharing | 🟡 (private links) | [Hevy](apps/hevy.md) (share card; public by default) | improve | R-SHR1, private by default |
| Analytics (PRs, e1RM, volume trends) | 🟡 | | | |

## Nutrition

| Feature | Myoza | Best reference | Verdict | Notes |
|---|---|---|---|---|
| Food search quality and speed | ✅ | [MyFitnessPal](apps/myfitnesspal.md) (size, but noisy duplicates) | keep | Myoza verified-only is an advantage |
| Barcode coverage | ✅ (OFF) | [MyFitnessPal](apps/myfitnesspal.md) (Premium-only) | keep | Free in Myoza |
| Photo logging accuracy | 🟡 | | | Nutrition5k test set |
| Adaptive targets / expenditure | 🟡 (needs weeks) | [Cronometer](apps/cronometer.md) (deficit explained, forecast date) | improve | R-GOAL1, R-ACT1 |
| Micronutrients | 🟡 | [Cronometer](apps/cronometer.md) (80+, D), MFP ~19 free | improve | Diary not yet studied |
| Recipes and import | ✅ | | | |
| Meal planning and groceries | ✅ | | | |
| Fasting | ✅ | | | |

## Health, recovery, medications, habits

| Feature | Myoza | Best reference | Verdict | Notes |
|---|---|---|---|---|
| Readiness / recovery score | 🟡 (sleep-only on Samsung) | | | R-HC1 |
| Sleep insights | 🟡 | | | |
| Medication reminders and adherence | 🟡 | | | |
| Supplement tracking | ✅ | | | |
| Cycle tracking | ✅ | | | |
| Symptom and mood correlation | ❌ | | | |
| Habit streaks | ❌ | [MyFitnessPal](apps/myfitnesspal.md) (streak flame, week ticks) | consider | |
| Hydration reminders | 🟡 | | | |

## Platform

| Feature | Myoza | Best reference | Verdict | Notes |
|---|---|---|---|---|
| Offline-first | ✅ | | | |
| Cloud backup / multi-device | ✅ | | | |
| Import from other apps (Strong/Hevy CSV, MFP) | ❌ | Hevy imports Strong CSV once | add | R-IMP1, switching cost |
| Export (CSV, health platforms) | 🟡 | | | |
| iOS / Apple Watch | ❌ | | | Strategy B |
| Localisation | ✅ (9 languages) | | | |
| Accessibility | 🟡 | | | |
