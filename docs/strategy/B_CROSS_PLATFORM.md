# B — Cross-platform and wearable compatibility assessment

_Prepared 2 Dec 2026. Platform facts were checked against current sources on this date (listed at the end); several
changed during 2026. Anything not verified is marked **(verify)**._

## 1. Summary

- **Phones:**
  - **Android:** any manufacturer, Android 11+ (current minimum), through standard APIs.
  - **iOS:** a new app sharing as much logic as possible via **Kotlin Multiplatform (KMP)**.
- **Phone UI:** keep Jetpack Compose on Android and use **Compose Multiplatform** for the iOS phone UI.
- **Native code stays native:** HealthKit, the watch app, Sign in with Apple, StoreKit, widgets and Live Activities
  are written in **Swift/SwiftUI**.
- **Watches with full interactive workouts:** Wear OS (Samsung, Pixel, Xiaomi Watch 2/5, OnePlus, Mobvoi…; already
  built) and **Apple Watch** (new SwiftUI app). **Garmin** is the third native target, built with Connect IQ, with
  fewer capabilities.
- **Everything else through health hubs first:** Health Connect on Android and HealthKit on iOS carry data from
  Fitbit, Garmin, Xiaomi, Oura, WHOOP, Polar, Withings and others **without partner deals**. Vendor cloud APIs are
  added only where a hub is missing and the vendor's terms allow AI use.
- **Universal live heart rate:** support standard **Bluetooth heart-rate straps and armbands** (any brand) on both
  phone platforms. This is cheap, and it reaches users whose watch can't run Myoza.
- **Do first, on this PC, at no cost:**
  - Move the core logic to KMP (no user-visible change).
  - Build the health/wearable abstraction layer.
  - Add Bluetooth heart-rate support.
  - Optionally prototype Garmin in its Windows simulator.
- **iOS starts when** a Mac, an iPhone and an Apple Watch are available.

## 2. Architecture

### Options compared (1 = poor, 5 = best)

| Option | Native feel | Visual quality | Wearables | Code reuse | Maintainability | Complexity | Size | Verdict |
|---|---|---|---|---|---|---|---|---|
| Separate native iOS app (Swift), no sharing | 5 | 5 | 5 | 1 | 2 | 2 | 5 | Two codebases of the core logic; divergence bugs in sync and progression. Rejected. |
| **KMP shared logic + Compose on Android + Compose Multiplatform on iOS + SwiftUI watchOS** | 4 | 4–5 | 5 | 4–5 | 4 | 3 | 4 | **Recommended.** Myoza's UI is fully custom (AMOLED black, own components), so a platform-specific look matters less; the parts users notice as "native" stay native. |
| KMP shared logic + fully native SwiftUI iOS UI | 5 | 5 | 5 | 3 | 3 | 3 | 5 | Good fallback for "hero" screens if Compose on iOS disappoints in testing. |
| Flutter or React Native rewrite | 3 | 3–4 | 2–3 | 4 | 3 | 1 | 3 | Throws away working Android and Wear code; watch apps would still be native. Rejected. |

Compose Multiplatform for iOS has been stable since version 1.8.0 (May 2025); 1.11.0 (May 2026) supports iOS 14+. Its
known weak spots are text input feel and UI-test tooling, which can be mitigated, and screens can be made native
individually.

### What moves where

| Today (Android) | Future |
|---|---|
| `core:domain`: 3,898 lines of pure Kotlin. Java-only imports: `java.time`, `UUID`, `MessageDigest`, `AtomicLong` | KMP `commonMain`: swap to `kotlinx-datetime`, `kotlin.uuid`, a common hash function and atomicfu. Bounded refactor; all 86 unit tests keep running. |
| `core:data`: Room 2.8 + KvStore + backup | Room KMP (supported) in `commonMain`; database drivers per platform. |
| `core:sync`: Wear Data Layer | Shared protocol (`PeerInfo`, `TodayPayload`, events) in common code; transport per platform (Wear Data Layer / WatchConnectivity / Connect IQ messaging). |
| App: Health Connect, ML Kit, CameraX, WorkManager, Firebase Android SDK, Play Billing | `expect`/`actual` interfaces: `HealthSource`, `BarcodeScanner`, `TextRecognizer` (ML Kit / Apple Vision), `Scheduler`, `AuthProvider`, `BillingProvider`. Firebase through the REST API or a KMP wrapper (verify). API client moves to Ktor. |
| App UI: Compose, about 14,600 lines | Gradually moved to Compose Multiplatform. Android-only screens stay in `androidMain`. |
| Wear app: Compose for Wear OS | Unchanged. Apple Watch gets a SwiftUI app using the shared logic (KMP supports watchOS targets). |

### Health and wearable abstraction (shared, needed even for Android alone)

- **`Capability` model per source:** heart rate (live or history), HRV, resting HR, sleep (stages?), steps, SpO₂,
  skin temperature, body composition, workouts, motion stream, haptics, workout control. Myoza asks "is it
  available?" and adapts. Missing data never blocks a feature.
- **Source registry:** every record keeps its origin (device, app, platform), timestamps, measurement method and
  quality. Health Connect and HealthKit already expose data origins.
- **De-duplication:** when two apps report the same workout or sleep, prefer the source the user picked, then the
  richer one (device > phone estimate). Overlapping time windows collapse into one record. Never add up energy
  across sources, a rule already established for nutrition.
- **Privacy:**
  - No location permissions, and route and GPS fields are dropped on import.
  - Read scopes are requested per feature, only when the user enables it (as with cycle import).
  - Health data never leaves the device except in the user's own backup.

## 3. Smartphones

| Platform | Support | How | Notes |
|---|---|---|---|
| Android: Samsung, Pixel, Xiaomi/Redmi/POCO, OnePlus, Motorola, Oppo/Realme, Nothing, Sony… | **Yes (current app)** | Standard Android APIs, Health Connect (built in from Android 14; an app before that), Play Billing | Minimum Android 11 (minSdk 30). Lower-end devices: the app is 67.6 MB and works offline; a mid-range device benchmark is still to do. Some Chinese ROMs kill background work aggressively, which affects reminders and sync (needs per-OEM guidance; seen widely in other apps). |
| Android without Google services (Huawei phones since 2019) | **Partial** | The app runs; no Play Billing, no Firebase push, no Health Connect | Low priority outside China. |
| iOS (iPhone) | **Planned** | KMP + Compose Multiplatform + Swift (HealthKit, StoreKit 2, Sign in with Apple) | Needs macOS + Xcode (current Xcode requires recent macOS), an iPhone for HealthKit and camera, and the Apple Developer Program ($99/year) for TestFlight and the App Store. |

## 4. Wearable matrix

Integration levels: **1** full native app with workout control · **2** limited native app · **3** live sensor data ·
**4** health-history sync · **5** notifications and reminders · **6** indirect via Health Connect / HealthKit ·
**7** no meaningful integration.

| Ecosystem | Best level | Native app? | Control workouts from wrist? | Live sensors | History Myoza can import | Paid programme / agreement | Hardware to test | Doable on this PC now? | Restrictions | Complexity | Priority |
|---|---|---|---|---|---|---|---|---|---|---|---|
| **Samsung Galaxy Watch** (Wear OS 3+) | **1** (built) | Yes | Yes (implemented) | HR, motion via Health Services | Health Connect (Samsung Health writes most types) | None for Health Connect; Samsung Health Data/Sensor SDK needs partner approval to ship | Galaxy Watch Ultra (owned) | Yes | Samsung-exclusive metrics (BIA body composition, antioxidant index) need the Samsung SDK + approval | Done; real-session tests pending | **Done; finish B12 tests** |
| **Google Pixel Watch** (Wear OS) | **1** | Yes (same app) | Yes | Health Services | Health Connect (Fitbit app on the phone) | None | Pixel Watch for final QA (emulator meanwhile) | Yes | Fitbit Web API off since 2 Nov 2026; on iPhone, Fitbit/Pixel data needs the Google Health API | Low | High (just QA) |
| **Other Wear OS** (Xiaomi Watch 2/5, OnePlus Watch, Mobvoi TicWatch, Fossil…) | **1** | Yes (same app) | Yes | Health Services (varies by device) | Health Connect via their phone apps (Mi Fitness supports it) | None | None needed beyond the emulator; spot-check devices via user beta | Yes | Older Wear OS 2 devices excluded (watch minSdk 33) | Low | High |
| **Apple Watch** (watchOS) | **1** | Yes (SwiftUI + shared KMP logic) | Yes: workout sessions, HR, motion, haptics, Digital Crown | HKWorkoutSession, CoreMotion | HealthKit (also carries Garmin, Oura, WHOOP, Withings data written to Apple Health) | Apple Developer $99/year | Mac + iPhone + Apple Watch | **No** (no macOS) | watchOS UI must be SwiftUI; App Store review; HealthKit rules (no health data for ads) | High (4–6 weeks after iOS) | **High** (second most important watch platform) |
| **Garmin** (Forerunner, Fenix, Venu, Epix, Instinct…) | **2** | Yes: Connect IQ app (Monkey C) | Yes, but simplified: start/stop, sets, reps, weights via buttons; small UI toolkit and memory | HR, accelerometer on device | Through Health Connect / Apple Health where Garmin Connect writes data **(verify which types)**; Garmin Health API needs business approval (new applications reported paused in 2026) | Connect IQ SDK and store: free; Health API: approval, possibly fees (conflicting sources) | A Garmin watch (about €200–300) | **Partly**: SDK + simulator run on Windows | Device fragmentation (screen shapes, memory); phone messaging through Garmin Connect Mobile | Medium–high | **Medium**: large serious-training audience; after Apple Watch |
| **Fitbit** (Charge, Inspire, Versa, Sense) | **4/6** | No third-party watch apps (platform effectively closed **(verify)**) | No | No | Android: Health Connect (Fitbit app writes it). iPhone: Google Health API (restricted scopes, privacy and security review) | Google Health API review (free, but restricted) | None | Partly (Android via Health Connect) | Legacy Fitbit Web API switched off 2 Nov 2026; users must re-consent | Low (Android), medium (iOS) | Medium |
| **Xiaomi Smart Band / HyperOS (Vela) watches** | **6** | No public SDK found | No | No | Health Connect via Mi Fitness (Android); Apple Health via Mi Fitness (iOS, verify types) | None | None | Yes (Android) | Closed watch platform | Low | Medium (big market, cheap via hub) |
| **Amazfit / Zepp** | **2** (possible) / 6 | Zepp OS mini programs (JavaScript) | Possible: device-side app with sensor access | On device | Health Connect / Apple Health via the Zepp app (verify types) | Free developer platform; Zepp app store | An Amazfit watch to test | Partly (Zepp simulator) | Smaller user base; different API levels per device | Medium | Low–medium (later) |
| **Huawei** (HarmonyOS watches) | **2/6** (unverified) | HarmonyOS wearable apps (Huawei developer account, AppGallery) | Possible in principle | Possible | Huawei Health Kit needs approval; Health Connect support limited **(verify)** | Huawei developer verification | Huawei watch | No | Mostly China-focused; separate store | High | Low |
| **Polar** | **3 + 4** | No (closed watch OS) | No | **Yes**: Polar BLE SDK streams HR/RR/accelerometer from Polar sensors and some watches; standard BLE HR for all | AccessLink API (open registration, OAuth) or Health Connect / Apple Health | Free with registration | A Polar strap/watch for live testing | Yes (BLE on Android) | AccessLink licence terms (check AI use) | Medium | Medium (via generic BLE first) |
| **Suunto** | **4/6** | No (except older SuuntoPlus scripting, verify) | No | Standard BLE HR (some models) | Apple Health / Health Connect via the Suunto app (verify); Suunto API partner programme | Partner application | None | Partly | Partner approval | Low via hub | Low |
| **COROS** | **4/6** | No | No | Standard BLE HR broadcast (some models) | Partner API by application; Apple Health / Health Connect (verify) | Partner application | None | Partly | Partner approval | Low via hub | Low |
| **Oura** | **6** | No | No | No | Health Connect / Apple Health (Oura writes there). Oura API v2 exists, but its 2026 agreement restricts AI processing, and Gen3 users without membership lose API access | Approval beyond 10 users | None | Yes (Android hub) | **Don't use the Oura API for the AI coach**; hub data is the user's own consent | Low | Medium (via hub only) |
| **WHOOP** | **4/6** | No | No | WHOOP broadcasts HR over BLE (verify) | WHOOP API v2 (free now, approval beyond 10 members); Apple Health / Health Connect (verify) | Approval | None | Partly | Terms may change | Low–medium | Low–medium |
| **Withings** (scales, watches) | **6 / 4** | No | No | No | Health Connect / Apple Health (weight, body fat); Withings public API | Free developer account (verify) | Optional | Yes | — | Low | Medium (body composition) |
| **Strava** | **5** (export only) | — | — | — | Avoid as a data source: its terms bar AI use and restrict display | Strava API agreement | — | — | **Incompatible with the AI coach**; at most an optional "upload my workout to Strava" | Low | Low |
| **Generic BLE heart-rate straps** (Polar H10, Garmin HRM, Wahoo, Coospo…) | **3** | — | — | **Yes**: standard Bluetooth Heart Rate Profile, any brand | — | None | A cheap strap (about €30–60) | Yes (Android); iOS later | Bluetooth permissions only (no location needed on Android 12+ with `neverForLocation`) | Low–medium | **High**: universal |

**Notifications and reminders (level 5)** work on every watch that mirrors phone notifications, which is nearly all of
them. Myoza's reminders therefore reach Fitbit, Xiaomi, Garmin, Huawei and Amazfit wrists today without any
integration.

## 5. Development sequence

Every phase keeps the existing backlog (BACKLOG.md) intact and must not regress its acceptance journeys.

| Phase | Content | Needs | Can start now? |
|---|---|---|---|
| **0** | Finish what is agreed: physical sessions (B12), store readiness, remaining backlog; research Waves 1–2 (deliverable A) | Your sessions and trials | Yes |
| **1** | KMP foundation: `core:domain` → `commonMain`; Room KMP; shared protocol and API client (Ktor); `expect`/`actual` service interfaces. Android stays identical (tests prove it) | Nothing | Yes |
| **2** | Health and wearable abstraction: capability model, source registry, de-duplication, broader Health Connect reads (other apps' workouts, body composition, skin temperature); generic **BLE heart-rate** support on Android | A BLE strap (optional, about €40) | Yes |
| **3** | iOS app: Compose Multiplatform UI on the shared core; HealthKit, StoreKit 2, Sign in with Apple, camera/Vision; TestFlight | Mac (or cloud macOS), iPhone, Apple Developer ($99/year) | No, prepare only |
| **4** | Apple Watch app: SwiftUI workout controller with the same event protocol and offline logging as Wear OS; WatchConnectivity transport | Apple Watch (+ Phase 3) | No |
| **5** | Garmin Connect IQ app: workout controller subset; Connect IQ Mobile SDK messaging; Garmin data via hubs | Garmin watch (about €250) for final testing | Simulator only |
| **6** | Optional cloud APIs where hubs are missing and terms allow: Google Health API (Fitbit/Pixel users on iPhone), Polar AccessLink, Withings; Zepp OS mini app if demand exists | Approvals / reviews | Later |

## 6. What can be developed and tested now without spending money

- Phase 1 (KMP refactor) and Phase 2 (abstraction, broader Health Connect, BLE HR with emulator-simulated data,
  unit tests).
- Garmin Connect IQ prototype in the Windows simulator; Zepp OS prototype in its simulator.
- Android competitor research (deliverable A Wave 1).
- iOS **design and shared-code readiness**, but no iOS build. Even compiling Kotlin for iOS targets needs Apple's
  toolchain on macOS.

## 7. Hardware and accounts

| Item | Needed for | Worth it? | Approximate cost (verify) |
|---|---|---|---|
| Mac with Apple silicon (a used M1/M2 Mac mini is enough) | Any iOS/watchOS build, Simulator, signing | **Yes, when iOS starts** | €400–700 used |
| Cloud macOS (GitHub Actions macOS runners, Xcode Cloud 25 h/month with the Apple programme) | CI builds and Simulator tests without a local Mac | Complement, not a replacement (no interactive debugging) | Free tier limited; paid beyond |
| iPhone (iOS 18+ capable, for example a used iPhone 12/13) | HealthKit, camera, real performance | **Yes** | €200–350 used |
| Apple Watch (for example a used SE 2nd gen or Series 6+) | Watch app, sensors, haptics | **Yes** (if Apple Watch is a priority) | €120–250 used |
| Apple Developer Program | TestFlight, App Store, some capabilities | When iOS is ready for testers | $99/year |
| Google Play Console | Android release, real billing verification | When Android is ready to ship (already in B6) | $25 once |
| Garmin watch (for example a Forerunner 165) | Connect IQ real-device testing | Only when Phase 5 starts | about €250 |
| Bluetooth HR strap | Live HR testing on phones | Cheap and useful | €30–60 |
| Pixel Watch, Fitbit, Xiaomi band, Oura, WHOOP, Huawei, Amazfit | — | **No**: covered by the Wear OS emulator, hubs and beta testers | — |
| Samsung Health / Garmin Health / Google Health API partner applications | Exclusive metrics, iPhone-side Fitbit data | Later, only for proven demand | Free, approval-based |
| More RAM for this PC (if upgradable) | Running two emulators + IDE | Nice to have | €50–100 |

## 8. Main restrictions and risks

- **Fitbit:** the legacy Web API stopped on 2 Nov 2026. The Google Health API needs Google OAuth, restricted-scope
  review and user re-consent.
- **Samsung:** Health Data SDK distribution needs partner approval. Health Connect is the practical route and is
  already implemented.
- **Garmin:** the Connect IQ SDK is free. Health API access is approval-based; new requests were reported paused in
  2026, and fee terms conflict between Garmin's own pages.
- **AI bans:** Strava's API terms forbid AI use of its data, and Oura's 2026 agreement restricts AI processing.
  Myoza's AI coach must not consume those APIs. Data that users route through Health Connect / HealthKit is governed
  by the platform's consent model instead **(confirm with a lawyer before launch)**.
- **Apple:** builds require Xcode on macOS, and App Store uploads require recent Xcode/SDK versions.
- **Huawei and Xiaomi HyperOS:** limited or closed third-party platforms outside China.

## Sources

- Fitbit Web API shutdown, Google Health API: [Google Health API: Get started](https://developers.google.com/health/get-started) · [About the Google Health API](https://developers.google.com/health/about?hl=en) · [Google Health API scopes](https://developers.google.com/health/scopes) · [Health & Fitness developer newsletter](https://developers.google.com/health/newsletters) · [Thryve: Fitbit API deprecation](https://www.thryve.health/blog/fitbit-api-deprecation) · [Momentum migration guide](https://www.themomentum.ai/blog/fitbit-web-api-deprecation-google-health-migration)
- Samsung Health Data SDK: [Samsung Health Data SDK](https://developer.samsung.com/health/data) · [App creation process](https://developer.samsung.com/health/data/process.html) · [FAQ](https://developer.samsung.com/health/data/faq.html) · [Data SDK migration webinar recap](https://developer.samsung.com/health/blog/en/2026/10/23/migrate-to-the-latest-samsung-health-data-sdk-webinar-recap)
- Garmin: [Connect IQ SDK](https://developer.garmin.com/connect-iq/sdk/) · [Garmin Health API](https://developer.garmin.com/gc-developer-program/health-api) · [Program FAQ](https://developer.garmin.com/gc-developer-program/program-faq) · [Terra: Garmin developer program pause](https://tryterra.co/blog/garmin-connect-developer-program-pause) · [Garmin forum: access paused](https://forums.garmin.com/apps-software/mobile-apps-web/f/garmin-connect-mobile-andriod/441607/garmin-connect-api-access-paused-for-months-what-are-startups-supposed-to-do)
- Compose Multiplatform iOS: [CMP 1.8.0, iOS stable](https://blog.jetbrains.com/kotlin/2025/05/compose-multiplatform-1-8-0-released-compose-multiplatform-for-ios-is-stable-and-production-ready/) · [CMP 1.11.0](https://blog.jetbrains.com/kotlin/2026/05/compose-multiplatform-1-11-0) · [Compatibility and versions](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html)
- Xiaomi: [Xiaomi Watch 5 review (Wear OS 6)](https://www.wareable.com/smartwatches/xiaomi-watch-5-review) · [Xiaomi HyperOS](https://www.mi.com/global/hyperos) · [Watch S5 / Band 11 (HyperOS 4)](https://www.fonearena.com/blog/?p=493251)
- Strava: [TechRepublic: Strava tightens API access](https://www.techrepublic.com/article/news-strava-api-scraping-crackdown/) · [Terra: Strava API changes 2026](https://tryterra.co/blog/strava-api-changes-2026) · [DC Rainmaker: Strava changes](https://dcrainmaker.com/2024/11/stravas-changes-to-kill-off-apps.html/comment-page-1)
- Oura, WHOOP, Polar: [The Oura API](https://support.ouraring.com/hc/en-us/articles/4415266939155-The-Oura-API) · [Terra: Oura API restrictions](https://tryterra.co/blog/oura-api-ai-apps-access-permissions-commercial-restrictions) · [Terra: WHOOP API 2026](https://tryterra.co/blog/whoop-api-data-access-permissions-limitations-2026) · [Polar AccessLink API v3](https://www.polar.com/accesslink-api/)
- Zepp OS: [Zepp OS docs](https://docs.zepp.com/docs/intro/using/) · [Quick start](https://docs.zepp.com/docs/v2/guides/quick-start/)
- Apple: [Membership details](https://developer.apple.com/programs/whats-included/?product=WM) · [Enrollment](https://developer.apple.com/support/enrollment/) · [Compare memberships](https://developer-mdn.apple.com/support/compare-memberships)
