# Testing

## Automated
| Suite | Command | Result (1 Dec 2026) |
|---|---|---|
| Domain unit tests (model discovery rules, session engine, sync convergence, progression, readiness, rep counter, validator, generator, bundle parser) | `./gradlew :core:domain:test` | 44 passed |
| Data instrumentation (schema v1 migration validation, event dedup/projection, backup round-trip + idempotent restore) | `ANDROID_SERIAL=emulator-5554 ./gradlew :core:data:connectedDebugAndroidTest` | 3 passed |

UI automation helpers: `scripts/drive.py` (UI Automator dump + taps) and `scripts/dev.sh`. Screenshots: `qa/screens/` (not committed).

## Emulator verification (Medium Phone API 37 + Wear OS XL Round API 37, paired)
| Area | Verified |
|---|---|
| Personal seed → Today (Tue = Workout B, adaptation 1/8, Italian machine names) | ✅ |
| Review weights, never-invented starting weights, weight dialog | ✅ |
| Guided flow: prepare, weigh-in (82.4 kg recorded into the session), begin lifting | ✅ |
| Set timing, Discreet Set Mode full-screen black overlay with grey End Set | ✅ |
| Confirm reps/weight/difficulty while rest counts down; auto-advance to next exercise | ✅ |
| End workout early → local summary (completion, volume, next-time recommendation +5 kg) | ✅ |
| AI post-workout report (gpt-6.2-sol), Friday + Monday reports, coach chat | ✅ |
| Monday report retry after interruption | ✅ |
| Watch: home, set screen, rest ring, weight editor (± and crown), confirm reps + difficulty, actions, exercise list | ✅ |
| Start on watch → shows on phone; end on phone → watch confirms in ~2.5 s; confirm on watch → phone in ~2.4 s | ✅ |
| Offline: watch in airplane mode logs a full set while phone edits weight; reconnect → identical 7-event logs on both, same state | ✅ |
| Heart rate (Health Services synthetic) displayed and attached to sets | ✅ (synthetic) |
| Health Connect permissions, read sleep/HRV/RHR/steps (simulated records), readiness 79 on Today | ✅ (simulated data) |
| Morning prep + departure notifications | ✅ |
| Programme versions: apply → new version; restore previous version | ✅ |
| Programme version history | ✅ |
| Demo gallery: all 20 scenes reviewed at start/mid/finish; 4 poses corrected | ✅ |
| Translations (9 languages): Italian, Chinese, Arabic screens checked; Arabic RTL layout with correctly ordered numeric ranges (2 × 10–12) | ✅ |
| Language switch EN ↔ IT ↔ AR without stale splash window | ✅ |
| Release (R8) builds: same signing certificate on both APKs, no API key inside the phone APK | ✅ |
| Release: personal setup → Today; watch receives plan; start on watch → continue on phone → sets started/ended/confirmed on both → end on watch → local summary; "Done for today" on watch; discard syncs | ✅ |
| Release: Progress, Library, Coach ("AI coach not connected"), Settings › AI coach (no key), Body — no crashes | ✅ |
| Release sync latency (watch→phone / phone→watch) | 2.2–2.5 s |
| In-place upgrade (`adb install -r`) keeps an active session | ✅ |
| AI routing (debug, real OpenAI calls): brief, exercise setup and simple chat on gpt-6-luna; nuanced chat escalates to gpt-6.2-sol (Economy) / gpt-6.2-astra (Max) | ✅ |
| 0.3.0 (emulator, generated test photos): Library "All" A–Z; predictive back keeps shrinking to nothing (recorded frame by frame), cancelled swipe restores the page | ✅ |
| 0.3.0: weight goal type (karting → fight → karting) changes title + icon on Body and Today; "Add a weight goal" when none | ✅ |
| 0.3.0: progress photo analysis — two photos (daylight bedroom vs warm-lamp hallway, different distance/tilt) → cut out, same size/position, matched colour; model auto-download handled | ✅ |
| 0.3.0: machine scan (2 photos) → Technogym / Selection 900 - Leg Press / seat 7 / 5 kg steps; scale scan → Withings Body Smart + 9 metrics + specs (web search) | ✅ |
| 0.4.0 accounts (debug ↔ Firebase Local Emulator Suite): sign-up/sign-in; existing install adopted into the account's database; Sync now → Firestore backup; sign out; wiped app + sign-in → restore (plan + history back) | ✅ |
| 0.4.0 offline queue: coach question in airplane mode → "saved" → answer arrives ~40 s after reconnect | ✅ |
| 0.4.0 gym-plan import: photo of an Italian scheda → transcription, critique, suggested plan with reasons (74 s); chat request "add squat back" updates the plan; apply → active programme | ✅ |
| 0.4.0 feedback: Italian suggestion → Firestore with original + English implementation prompt; `scripts/feedback_digest.py --emulator` writes the themed digest | ✅ |
| Gemini 4 / Claude live discovery | unit-tested with realistic model lists; no Gemini/Anthropic key available to call live |

## Physical devices (S24 Ultra SM-S928B + Galaxy Watch Ultra SM-L715F, Android 17, 1 Dec 2026)
| Area | Result |
|---|---|
| Release 0.1.1 installed over wireless debugging on both; same certificate | ✅ |
| Personal setup → Today (Tue = Lower + Core + Shoulders, adaptation 1/8, Italian machine names) | ✅ |
| Watch receives today's plan from the phone over the Data Layer | ✅ |
| Start on watch → phone workout service starts; discard on phone → watch back to Start in ~3.4 s | ✅ |
| In-place upgrade 0.1.0 → 0.1.1 keeps the active session and saved AI key | ✅ |
| Watch hardware: Samsung heart-rate sensor + STMicro lsm6dsv accelerometer/gyroscope present; heart-rate and notification permissions granted | ✅ |
| 0.2.0: live model check on the phone (ChatGPT key) → luna / sol / astra; Check for new models; morning brief on Today (no invented weights) | ✅ |
| Real heart rate, rep counting, haptics, Health Connect data, reminders, battery, tile | ⏳ needs the watch worn / a real session |

Wireless-debugging tips: the watch's Wi-Fi sleeps with the screen off — keep it on the charger with *stay awake while charging* (`adb shell svc power stayon true`); if the router blocks device-to-device traffic, connect watch + PC to the PC's Mobile hotspot (2.4 GHz). `adb reconnect offline` revives a dropped watch.

## Physical device checklist (remaining, on S24 Ultra + Watch Ultra)
1. Install release APKs (docs/INSTALL.md); confirm phone and watch connect (watch home shows today's plan).
2. Start a set on the watch, end on the phone and vice versa during a real session.
3. Rep counting accuracy per exercise (expect good on presses/pulldowns/curls/raises, weak on leg press/curl/calf — the app still asks you to confirm).
4. Heart rate during sets and cycling; rest-end haptic on wrist and phone.
5. Discreet mode in the gym (trigger the one-time Android full-screen hint at home first).
6. Health Connect: Samsung Health › Settings › Health Connect sync enabled; check sleep/HRV/resting HR appear in Myoza › Settings › Health Connect.
7. Reminders arrive at 05:45 / 06:20 on training days only; nothing on Wed/Sat/Sun.
8. Watch battery over a 2-hour session; screen timeout/ambient behaviour.
9. Tile on the watch face carousel.
