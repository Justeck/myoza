# Waistline (open source)

| | |
|---|---|
| Repo | github.com/davidhealey/waistline (local clone, studied 2 Dec 2026) |
| Licence | **GPL-3.0: study only** |
| Stack | Cordova + Framework7 (JavaScript), Android, offline, OFF + USDA search, no ads, no IAP |
| Depth | Focused (FAQ + goals code), Wave 1 |

## What is worth learning (D, code + FAQ)

- **Weekly / rolling energy budget ("auto-adjust"):**
  - The goal for today is the base goal minus the surplus or deficit accumulated earlier in the period, **spread over the days left**: the days left in the week, or a fixed 2 for a rolling average.
  - It is floored at 0.
  - This is "calorie banking" in a few lines of logic.
- **Per-weekday goals:** each nutrient can have one shared value or seven day-specific values (training days vs rest days). Other options:
  - a **"minimum goal" flag**, so a target is a floor (protein, fibre) rather than a ceiling;
  - a **"percent goal"**, where a macro is a % of the day's energy goal.
- **Exercise:** negative-kcal diary entries raise that day's energy goal. Quick add is long-press + → a number (negative for burned).
- **Foods are referenced, not copied:**
  - foods can't be deleted, only **archived**;
  - "Clone item and archive original" keeps old diary entries correct when label data changes.
- **Customisation:**
  - user-defined meal names;
  - the tracked nutrient list and body stats;
  - which nutrients show in the diary footer;
  - "prompt for quantity when adding".
- **Integration:** intervals.icu for training load.

## Ideas for Myoza (→ CANDIDATES.md)

- **R-BANK1** Optional weekly calorie budget: over or under eating today re-spreads across the rest of the week. It is shown and explained, and capped so a day never drops below a safe floor (ties to R-ED1).
- **R-GOAL2** Training-day vs rest-day targets, plus floor-type targets (protein and fibre are minimums, not limits). Check against Myoza's current day-type logic first.
- **R-ARC1** Verify that Myoza diary entries survive food edits and deletes: snapshot or version the food, as Waistline does with archive + clone.
