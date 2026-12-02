# Store readiness (Google Play first; App Store later)

_2 Dec 2026. Nothing here has been submitted: there are no developer accounts yet (see BLOCKERS B6). This is the
checklist and the prepared answers, so publishing is a fill-in exercise._

## Listing
- **Name:** Myoza — training & nutrition coach. **Category:** Health & Fitness. **Content rating:** Everyone (no UGC between users; share links are private and template-only).
- **Short description:** Your gym and nutrition coach: guided workouts on phone and watch, food tracking, recipes and an AI coach.
- **Screenshots:** phone (Today, workout, Food, recipes, coach) and watch (home, set, food page) — taken from release builds on the S24 / Watch Ultra.
- **Website / privacy:** https://myoza.app · https://myoza.app/privacy · account deletion: https://myoza.app/delete-account

## Data safety (Play) — prepared answers
| Data type | Collected? | Shared? | Purpose | Notes |
|---|---|---|---|---|
| Email address, user ID | Yes (account) | No | Account management | Firebase Auth |
| Health & fitness (workouts, food diary, body measurements) | Yes, only if a cloud account is used (backup) | No | App functionality | Encrypted in transit; user can delete |
| Photos (meal / label / progress) | Meal photos: processed, not stored | Sent to AI processor (OpenAI) only on request | App functionality | Progress photos stay on device unless backed up |
| Messages to the coach | Processed, not stored by Myoza | AI processor | App functionality | |
| Purchase history | Yes (store token, product) | No | App functionality, fraud prevention | |
| App interactions / diagnostics | No | — | — | No analytics SDK |
- Data is encrypted in transit: **yes**. Users can request deletion: **yes** (in app + web page).
- Processors (not "sharing" under Play's definition): Google Firebase, Cloudflare, OpenAI.

## Health Connect
- Read: heart rate, HRV, sleep, steps, resting HR, weight, body fat (training/recovery personalisation).
- Read (optional, asked only from the Cycle screen): menstruation periods and flow, plus read-history access where available, to import cycle history into cycle tracking. Never written, never shared.
- Write: nutrition and hydration (diary mirroring; deletions mirrored).
- Permission rationale activity is declared (`ACTION_SHOW_PERMISSIONS_RATIONALE`); the Play Health Connect declaration form must list each type with the purpose above.

## Health / nutrition claims
- No medical claims; disclaimers in onboarding and Goals & targets ("general nutrition guidance, not medical advice").
- Safety floors in targets; no diagnosis; medications are user-logged, private, never shared; the coach never suggests doses, cycles or sources.

## Subscriptions & consumables
- One subscription (Myoza AI, €3.99/month) with a monthly AI allowance; credit packs as consumables at cost.
- Required disclosures shown before purchase: price, period, renewal, what the allowance covers ("about N meal photos"), how to cancel (store), nothing auto-charged beyond the subscription.
- Server-side verification: Play Developer API (purchases.subscriptionsv2 / products) — implemented as 501 until service credentials exist; SANDBOX only in development.
- BYOK path keeps every AI feature available without buying anything.

## Account deletion
- In app: Settings → account → Delete account (Firebase account, backup, Myoza server records via `DELETE /v1/me`).
- Web: https://myoza.app/delete-account (needs B10: privacy@myoza.app mailbox).

## Before submitting
- Release signing key + Play App Signing; add the release SHA-256 to `assetlinks.json` (B8) and Firebase (B7).
- New production OpenAI key and limits; `ENVIRONMENT=production` on the Worker (disables SANDBOX purchases).
- Delete the temporary QA test account from Firebase production.
- Review privacy policy and terms (currently drafts) with a lawyer for EU/UK/US.
