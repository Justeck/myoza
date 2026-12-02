# Loop Habit Tracker (open source)

| | |
|---|---|
| Repo | github.com/iSoron/uhabits (shallow clone, studied 2 Dec 2026) |
| Licence | **GPL-3.0: study only** |
| Stack | Kotlin (core multiplatform module + Android), offline, no account, no ads, no IAP |
| Depth | Focused (README + score model), Wave 1 |

## What is worth learning (D)

- **A forgiving habit-strength score instead of a fragile streak:**
  - It is an exponential moving average updated per day.
  - The decay depends on the habit's frequency, so a 3×/week habit isn't punished on its off days.
  - A few missed days after a long run lower the score a little; they do not reset it to zero.
  - This is the opposite of "don't break the chain", and of MyFitnessPal's streak flame.
- **Flexible schedules:** X times per Y days ("3 times per week", "every other day"), not just daily.
- **Other features:**
  - per-habit reminders with **check or dismiss from the notification**;
  - home-screen widgets;
  - CSV and SQLite export;
  - Tasker integration.
- Positioning: "all features for all users", no network, no account.

## Ideas for Myoza (→ CANDIDATES.md)

- **R-HAB1** Consistency score for training, logging and supplements, based on an EMA with frequency-aware decay (Myoza's own implementation), instead of streaks that reset.
  - The score is shown in progress reports and by the coach ("consistency 82%, steady").
- **R-HAB2** Act on reminders from the notification (done / snooze / skip) for supplements, medications and weigh-ins. Check what Myoza's reminders already offer.
