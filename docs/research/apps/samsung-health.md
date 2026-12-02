# Samsung Health (platform notes)

| | |
|---|---|
| Category | Platform / data source (the owner's phone and watch) |
| Studied | Through Health Connect on the owner's real Galaxy S24 Ultra (2 Dec 2026, O); not installed on the emulator (Samsung devices only) |
| Depth | Data availability only. The UI was not studied (owner device, personal data) |

## What reaches Myoza through Health Connect (O, real S24, 7 days)

- **Delivered:** sleep sessions with deep and REM stages, SpO₂, steps (69 daily values in 7 days).
- **Not delivered:**
  - **HRV**;
  - **resting heart rate**;
  - **menstruation**: 0 records with permissions granted, so either the cycle data stays in Samsung Health or none was logged;
  - an import was not possible to verify.
- **Consequence:** readiness runs on sleep only for Samsung users (B2). The queued fix is to derive resting HR from raw heart-rate samples, which need the watch's heart-rate data in Health Connect.

## Options (D, see B3)

- **Samsung Health Data SDK:**
  - gives direct access to Samsung-only types (HRV, skin temperature, cycle);
  - needs a partner application to Samsung and, for distribution, approval;
  - not integrated (B3).
- **Myoza's own watch app** already reads HR during workouts through Health Services. Resting HR or HRV outside workouts would need passive monitoring (battery cost; review before building).

## Ideas for Myoza

- Covered by **R-HC1** (more HC types and a resting-HR derivation) and **R-HC3**.
- Settings → Health should say plainly per source which data arrived in the last 7 days, so users understand why readiness is "sleep only". This is already partly done in the HC card; verify it.
