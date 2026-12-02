# OpenNutriTracker (open source)

| | |
|---|---|
| Repo | github.com/simonoppowa/OpenNutriTracker (studied 2 Dec 2026) |
| Licence | **GPL-3.0: study only** |
| Stack | Flutter (Android/iOS), local encrypted storage, optional self-hostable Supabase backend for reference foods |
| Depth | Focused (README + structure), Wave 1 |

## What it does well (D, README)

- **Cited formulas:**
  - Calorie targets follow IOM 2005, BMI follows WHO, macros follow WHO TRS 916, and activity burn follows the 2024
    Compendium of Physical Activities.
  - An in-app **Sources & References** screen links every paper.
- **Eating-disorder care:** the fasting timer opens with a **content warning** linking eating-disorder charities,
  with "Not for me" as a first-class answer.
- **Privacy:** no account; the diary is in **AES-256-encrypted storage** with the key in the Android Keystore / iOS
  Keychain; every network destination is listed; **zero ads or analytics SDKs**.
- **Portability:** JSON export and import of everything; CSV for diary, activities and tracked days; **QR sharing**.
- **Data sources:** Open Food Facts, USDA FDC (CC0), **German BLS (CC BY 4.0)**.
- **Diary:** Breakfast / Lunch / Dinner / Snack with **per-meal kcal targets**. Presets: Standard, OMAD (one meal a
  day), Five-small, Mediterranean, Two-meal, or custom.
- **Micronutrients:** day and week views for ten nutrients with optional reference-intake bars.
- **Inclusive:** non-binary calorie estimation grounded in published trans-health research; 11 languages; **kcal or
  kJ**; screen-reader support treated as a bug class.
- Water chip, optional fasting timer, 16 themes, Material You accent.
- **BYOK AI:** an AI model catalogue and credential storage, the same pattern as Myoza's BYOK.

## Ideas for Myoza (→ CANDIDATES.md)

- **R-SRC1** "Sources & References" screen listing the formula and dataset behind every number (targets, adaptive
  check-in, readiness, supplements' evidence grades). Builds trust, cheap.
- **R-ED1** Eating-disorder-aware wording and a one-time content note on fasting, aggressive deficits and the
  no-numbers mode, with "Not for me" as a first-class answer.
- **R-DATA1** Add the German BLS food table (CC BY 4.0, verify the version) next to USDA and CoFID. Improves
  German/EU coverage (Myoza ships in German).
- **R-MEAL1** Per-meal target presets (OMAD, two-meal, five-small, custom) feeding Myoza's local recommendations.
- **R-ENC1** Encrypt the local database (SQLCipher with a Keystore key) for health data at rest.
- **R-NB1** Calorie estimation option for non-binary users (published equations), and **R-KJ1** kJ display.
