# MedTimer (open source)

| | |
|---|---|
| Repo | github.com/Futsch1/medTimer (studied 2 Dec 2026) |
| Licence | **MIT: reusable with attribution** (check each dependency's licence before reusing code that depends on it) |
| Stack | Android (Java/Kotlin), Room, Robolectric tests; F-Droid + Play; fully offline |
| Depth | Focused (README + structure), Wave 1 |

## Features (D, README)

- Unlimited medications, each with its own reminders and simple daily defaults.
- **Cyclic schedules with breaks** (for example birth-control pills), specific weekdays.
- **Interval reminders**, including chains ("every 8 h", "B 2 h after A").
- **Weekend mode:** reminders move to a later time on chosen days.
- **Snooze and repeat** until confirmed; **alarm-type reminders** that sound even in silent mode.
- **Extra doses** added on the fly.
- **Adherence:** confirm or dismiss each reminder; history as chart, table and **calendar**; **CSV export** for
  healthcare providers; JSON backup.
- **Stock tracking** with out-of-stock reminders; **expiry-date** reminders.
- Tags and filters.
- Location-based snooze: **not for Myoza** (no location rule).

## How Myoza compares

| Feature | Myoza today |
|---|---|
| Supplement catalogue (evidence-graded) | ✅ (MedTimer has none) |
| Private medication logging + user-set reminders | ✅ |
| Cycles with breaks / interval chains / weekend mode | ❌ |
| Snooze / repeat until confirmed, alarm type | 🟡 (standard notifications) |
| Adherence history (calendar / chart) + export for a doctor | 🟡 (logged in diary; no adherence view or export) |
| Stock and expiry | ❌ |
| Watch quick-log | ✅ (MedTimer has no watch app) |
| Coach awareness | ✅ (unique to Myoza) |

## Ideas for Myoza (→ CANDIDATES.md)

- **R-MED1** Schedules: cycles with breaks, interval chains, weekend shift. Local logic, unit-testable.
- **R-MED2** Reminder actions in the notification (Taken / Skip / Snooze) with optional repeat until confirmed, and
  an "alarm" option for critical medications.
- **R-MED3** Adherence view (calendar + streak-free adherence %) and a PDF/CSV export for a doctor (local file, user
  shares it).
- **R-MED4** Stock count with "running low" and expiry reminders (also useful for supplements such as creatine).
- Code reuse possible under MIT. Myoza will likely reimplement in its own architecture (Compose + its own event
  model), crediting MedTimer if any code is adapted.
