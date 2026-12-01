# Blocker register

Format: problem · cause · attempts · alternatives · needed from owner · affected functionality.

## B1 — Real API key cannot be entered into release builds by the agent
- **Problem:** Release APKs ship without any API key (by design). Security rules prevent the development agent from typing a live API key into an app field.
- **Cause:** Secret-handling policy; release builds deliberately exclude `~/.myoza/secrets.properties`.
- **Attempts:** AI fully tested in debug builds using the developer key loaded from `~/.myoza/secrets.properties`.
- **Alternatives:** None needed — this is the intended production flow.
- **Needed from owner:** After installing the release APK, open Settings › AI coach → paste your key → Save & test (≈1 minute). Then delete/rotate the test key you shared in chat once you no longer need it.
- **Affected:** AI reports/chat/programme design on release builds until a key is entered (all local features work).

## B2 — Physical-device sensor behaviour unverified
- **Problem:** Heart rate, accelerometer rep counting, Samsung Health → Health Connect data and haptics were verified only with emulator/synthetic data.
- **Cause:** Needs the watch worn during a real session. Install, phone↔watch sync and sensor presence were verified on the real devices on 1 Dec 2026.
- **Attempts:** Health Services synthetic HR on the watch emulator (HR 120 shown and attached to sets); rep counter validated with synthetic signals in unit tests; Health Connect read path verified with simulated records written through Health Connect.
- **Needed from owner:** Run the physical-device checklist in `docs/TESTING.md` and report results.
- **Affected:** Accuracy of rep estimates, HR quality, Samsung Health data availability (HRV/sleep stages vary by device and settings).

## B3 — Samsung Health Data SDK not integrated
- **Problem:** Some Samsung-only metrics (e.g. body composition from Galaxy Watch BIA, antioxidant index) are not exposed via Health Connect.
- **Cause:** Samsung Health Data SDK requires Samsung partner approval for distribution.
- **Alternatives:** Health Connect (implemented) covers sleep, HRV, resting HR, steps, SpO₂, weight, body fat. Manual scale profiles cover body composition.
- **Needed from owner:** Only if you want Samsung-exclusive metrics: apply for Samsung Health partner access.
- **Affected:** Samsung-exclusive metrics only.

## B4 — One-time Android "Viewing full screen" hint in Discreet Set Mode
- **Problem:** The first time Myoza hides the system bars, Android shows a light-coloured hint once.
- **Cause:** System UI behaviour; cannot be suppressed by apps.
- **Alternative:** Trigger it once at home (start any set with Discreet mode on) so it never appears in the gym.
- **Affected:** First discreet set only.

## B5 — Firebase project for real accounts
- **Problem:** Cloud accounts, backup and feedback delivery need a Firebase project owned by you; creating accounts on your behalf isn't something the agent does.
- **Status:** Everything is implemented and verified against the Firebase Local Emulator Suite (sign-up/in, adoption of existing data, backup, restore on a wiped phone, feedback). Release builds without a project run in local-account mode (fully usable, no cloud backup) and can be moved to a cloud account later without data loss.
- **Needed from owner (≈10 min, free Spark plan):** follow docs/BACKEND.md › *Setting up the real project*, put `projectId`, `apiKey`, `appId` in `~/.myoza/firebase.properties`, then ask for a rebuild (or run `scripts/release.sh`) and deploy `backend/firebase/firestore.rules`.
- **Affected:** sign-in on other phones, cloud backup, feedback reaching you.

## Resolved
- Android 17 blocks apps from reaching local-network addresses (the Firebase emulator host) unless `ACCESS_LOCAL_NETWORK` is granted — debug-only permission added.
- Cloud restore on the same physical device skipped the download (device-id check) and could overwrite the backup with an empty state — pull is now driven by timestamps only, and uploads refuse to replace a real backup with an empty phone.
- Signing in then restarting immediately could lose the Firebase session / account record — synchronous account save and a short non-blocking pause before restart.
- Translation script 400 error (Responses API requires the word "json" in the input for `json_object`) — fixed.
- Monday report stuck "writing" when leaving the screen — AI work now runs on the app scope; pending reports auto-retry; manual retry button after 25 s.
- Lost publish of an event when the app was killed mid-publish — 10 s timeout per write, retry every 30 s, reconcile on start.
- Stale system splash window could cover the app after a language change — adopted the AndroidX SplashScreen API (kept until settings load) and always draw a frame.
- Numeric ranges reversed in Arabic ("12–10") — LTR isolates in strings and code-built labels.
- Occasional 10–25 s sync delay for watch confirmations — UI-scope cancellation skipped the immediate publish; dispatch is now non-cancellable and events also travel as direct messages.
- Watch offered "Start" for a workout already finished today — watch now shows "Done for today"; phone republishes today's card when a session starts/ends.
- AI settings kept showing the previous provider's "Connected" status after switching provider — status now resets per provider (0.1.1).
- Emulator pairing link dropped after reinstalling (Play services "0 connected") — environment only; fixed by restarting Play services on both emulators. Not an app issue.
