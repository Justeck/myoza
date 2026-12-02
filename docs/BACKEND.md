# Backend — accounts, cloud backup, Myoza cloud

Myoza is local-first: the phone's Room database is the source of truth and every feature works offline.
The backend adds **accounts**, **cloud backup / restore across phones** and the **feedback pipeline**, on
Firebase's free tier (Spark): Authentication + Cloud Firestore. No server code to run.

## Accounts
- Email + password via Firebase Auth (sign-up, sign-in, password reset, delete account).
- Sign-in needs a connection **once**; Firebase keeps the session on the device, so the app opens and
  works offline until the user signs out.
- `Accounts` (SharedPreferences) records the active account and selects the database file:
  `myoza-<uid>.db`. Several people can share a phone; signing out never mixes or deletes data.
  The first account to sign in on a phone adopts the pre-accounts database (`myoza.db`) so existing
  users keep everything.
- Builds without a Firebase project run in **local-account mode**; a local account can later be moved to
  a cloud account (Settings › Account) — its data is exported, the app restarts into the new account and
  imports it.

## Cloud backup / sync (`Cloud.sync`, `CloudSyncWorker`)
```
users/{uid}                 {email, name, updatedAt}
users/{uid}/backup/meta     {updatedAt, deviceId, parts, bytes, appVersion}
users/{uid}/backup/p{n}     {d: base64(gzip(backup JSON))}   — ≤700 KB per part
```
- Same format as local backups (`BackupManager`), minus device-only keys (API keys, model caches, sync bookkeeping).
- Two-way: if the cloud copy is newer than this install's last sync, it is **merged in first**
  (session events are append-only with unique ids; settings keep the newest value), then local state is
  uploaded. A safety check refuses to replace a real cloud backup with an empty phone.
- Triggered when the app goes to background, after a workout ends, every 6 h and on "Sync now";
  WorkManager waits for a connection, so gyms without signal never block anything.
- On a new phone the account's data is restored once right after sign-in (`RestoreScreen`).
- Progress photos are **not** uploaded (privacy); machine/scale photos neither.

## Offline request queue (`AiQueue`)
Coach chat, exercise questions, machine/scale scans, gym-plan reviews and feedback are stored when offline
(or when the connection drops mid-request) and run by `AiQueueWorker` as soon as there is a validated
connection; the user gets a notification with the result.

## Feedback pipeline
1. Settings › Send feedback stores the item on the phone and queues it.
2. When online, the user's cheapest AI model rewrites it as an implementation-ready prompt (English, with
   acceptance criteria), then both versions go to `feedback/{id}` (create-only for clients).
3. The developer runs `python -I scripts/feedback_digest.py` → `~/.myoza/feedback/feedback-<date>.md`:
   themes ranked by number of requests with one combined prompt each, then every item (original + prompt).
   Items without a prompt get one from the developer's key.

## Security rules
[`backend/firebase/firestore.rules`](../backend/firebase/firestore.rules): users read/write only
`users/{their uid}/**`; feedback is create-only with size and ownership checks. Deploy with
`npx firebase-tools deploy --only firestore:rules --project <id>` from `backend/firebase/`.

## Local development
`cd backend/firebase && npx firebase-tools emulators:start --project demo-myoza --only auth,firestore`.
Debug builds without `~/.myoza/firebase.properties` connect to it at `10.0.2.2` (emulator → host PC).
Android 17 blocks local-network addresses by default: debug builds declare `ACCESS_LOCAL_NETWORK` —
grant it once with `adb shell pm grant app.myoza android.permission.ACCESS_LOCAL_NETWORK`.

## Production project
`myoza-app` (display name Myoza) — Spark plan, Google Analytics off, Firestore `(default)` in `eur3`, Email/Password sign-in, rules deployed (`npx firebase-tools deploy --only firestore:rules --project prod` from `backend/firebase/`; `prod` alias in `.firebaserc`).

## Setting up a new project (reference)
1. console.firebase.google.com → Add project (Analytics off) → Build › Authentication › Sign-in method:
   enable **Email/Password** → Build › Firestore Database: create (production mode, EU region).
2. Project settings › Your apps › Add app › Android, package `app.myoza`.
3. Copy `projectId`, `Web API key` (apiKey) and `App ID` (appId) into `~/.myoza/firebase.properties`.
4. Deploy the rules (above), rebuild (`scripts/release.sh`).

## Myoza cloud (Cloudflare, `backend/cloudflare/`)
A Worker at `api.myoza.app` with a D1 database (`migrations/`), free plan, cron every 30 min.

| Area | Endpoints / pieces |
|---|---|
| Auth | Firebase ID token (RS256, Google JWKS) on every route; owner = verified email in `OWNER_EMAILS` |
| Managed AI | `POST /v1/ai/respond` — slot (cheap/mid/top) → model chosen server-side; reserve → call → settle in the `usage` ledger; per-minute, per-user-day and global caps |
| Billing | `POST /v1/billing/verify` (store purchase tokens; SANDBOX only outside production; Play/App Store verification pending accounts), `GET /v1/me` (plan, buckets, allowance), promotions |
| Contributions | `POST /v1/contributions` (templates only), cron AI triage on a separate admin budget (`reserveSystem`), owner review in the console |
| Releases | `GET /v1/content/index`, `/manifest`, `/releases/{v}` — sha256-verified incremental packages; rollback removes a release from the index |
| Shares | `POST/GET/DELETE /v1/shares` — 90-day private links, revocable, medications refused |
| Account | `DELETE /v1/me` — share links deleted, usage/purchase/submission records unlinked |
| Admin | `/v1/admin/*` — overview & finance, submissions, releases, pricing, promotions, costs, audit, feedback |

Secrets (`wrangler secret`): `OWNER_EMAILS`, `OPENAI_API_KEY`. Local: `npx wrangler dev --local` with
`~/.myoza/cloudflare.dev.vars`; tests: `python -I backend/cloudflare/test/api_test.py` (51 checks).
Static sites on Cloudflare Pages via `scripts/deploy_web.py`: `myoza.app` (site), `admin.myoza.app` (owner console),
`content.myoza.app` (recipe packs + photos).
