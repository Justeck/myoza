# Phone ↔ watch synchronisation

Protocol v1 (`core/sync/WearProtocol.kt`):

| Path | Type | Direction | Content |
|---|---|---|---|
| `/rm/ev/{sessionId}/{eventId}` | DataItem (urgent) | both | one `SessionEvent` JSON |
| `/rm/today` | DataItem | phone → watch | `TodayPayload`: plan with recommended weights, localised exercise names, settings |
| `/rm/evf` | Message | both | the same `SessionEvent` sent directly for low latency (best effort; DataItem stays authoritative, duplicates ignored by id) |
| `/rm/hr` | Message | watch → phone | live heart rate |
| `/rm/ping` / `/rm/pong` | Message | both | refresh request |

Capabilities: `myoza_phone`, `myoza_watch`. Both apps share `applicationId = app.myoza` and must be signed with the same key.

## Guarantees
- **Local first**: an action is stored in the device's Room DB before it is published, so losing connectivity never loses a set.
- **Store-and-forward**: DataItems are replicated by Google Play services when the devices reconnect. `publishPending()` retries unsynced events every 30 s during a workout and on app start; `reconcile()` re-reads all replicated items after restarts.
- **Idempotent**: events have UUIDs; inserts ignore duplicates; the reducer ignores replays.
- **Conflict resolution**: total order by (Lamport, origin, timestamp, id). Concurrent "start set" on both devices → the first in order wins, the other is ignored; "end set" for a set that is not active is a no-op; later confirmations overwrite earlier ones (last writer wins on the user's answers).
- **Sensor data**: if the phone ends a set the watch adds a `SetObserved` event with rep estimate and HR; the user's confirmed count always wins.

## Verified on emulators (paired via Wear OS app "Pair with emulator")
- Start on watch → phone shows the set (discreet overlay) — ✅
- End on phone → watch shows confirmation in ~2.5 s — ✅
- Confirm difficulty on watch → phone updates in ~2.4 s — ✅
- Events recorded while disconnected are delivered after reconnect (`published n/n`) — ✅
See `docs/TESTING.md` for the full matrix and what still needs physical devices.

## Latency notes
- Every action is persisted locally first, then sent twice: a direct message (`/rm/evf`, arrives in ~1–2 s while connected) and an urgent DataItem (store-and-forward, survives disconnection). The receiver ignores whichever copy arrives second.
- `WorkoutController.dispatch` persists and schedules publishing under `NonCancellable`: UI coroutines are often cancelled by the very state change the event causes, which previously left some events waiting for the 30 s retry loop.
- Measured on release builds (emulators): watch → phone 2.2–2.3 s, phone → watch 2.2–2.5 s for start set, end set, confirm, discard (includes ~1 s UI-dump overhead of the measuring script).
