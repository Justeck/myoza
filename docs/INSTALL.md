# Installing Myoza on your Samsung Galaxy S24 Ultra and Galaxy Watch Ultra

Signed release APKs are in `dist/` (`Myoza-phone-<version>.apk` for phones (arm64), `Myoza-phone-emulator-<version>.apk` for x86_64 emulators, `Myoza-watch-<version>.apk`). Both are signed with the project release key (`~/.myoza/myoza-release.jks`) — keep that key backed up; every future update must be signed with it.

## Phone
1. On the phone: Settings › About phone › Software information › tap *Build number* 7× → Developer options › enable **USB debugging**.
2. Connect by USB, accept the RSA prompt.
3. `adb install -r dist/Myoza-phone-<version>.apk`
4. Open Myoza → **Create account** (or sign in). Builds made on the owner's machine offer **Continue as …** in step 3 of setup (personal seed).
5. AI: **Myoza AI** works with your account (no key needed; store purchase required for the allowance). To use your own key instead: Settings › AI coach → choose a provider → paste the key → **Save & test**.
6. Food: Food tab › Recipes › download the region packs you want (foods and exercises are always included).
7. Settings › Health Connect → **Choose permissions** (Samsung Health must have “Health Connect” sync enabled in its settings).
8. Allow notifications when asked.

## Watch (Galaxy Watch Ultra, Wear OS)
1. Watch: Settings › About watch › Software › tap *Software version* 5× → Developer options › **ADB debugging** and **Wireless debugging** on.
2. Wireless debugging › *Pair new device* — on the PC: `adb pair <ip>:<pair-port>` (enter the code), then `adb connect <ip>:<port>`.
3. `adb -s <ip>:<port> install -r dist/Myoza-watch-<version>.apk`
4. Open Myoza on the watch, allow heart rate and notifications. The phone sends today's plan automatically (Sync button if needed).

## Accounts and cloud backup
Release builds use the Firebase project configured in `~/.myoza/firebase.properties` (`projectId`, `apiKey`, `appId` — from the Firebase console › Project settings › Your apps › Android). Without that file the build runs in **local-account mode** (everything works, nothing is backed up). An existing local account can later be moved to a cloud account in Settings › Account without losing data.

## Updating later
Same commands with `adb install -r …` — data is preserved because the package name and signing key stay the same. Do **not** install debug builds on top of release builds (different signature).

## Notes
- The phone and watch must both be release builds (or both debug) — the Wearable Data Layer only connects apps with the same signature.
- Physical-device behaviour still to verify: see `docs/TESTING.md` § Physical device checklist.
