# Version compatibility

Phones, watches and the server are updated at different times: the watch app updates separately from the phone app,
some users update late, and a cloud backup can be restored by an older or a newer install. Every Myoza version must
keep working with every other one. When that isn't possible, the user must be told which device to update, and their
data must never be lost.

## The rules (apply to every change)

1. **Formats only grow.** Add new fields as optional, with a default. Never rename or remove a field, an enum value,
   a workout event type, a kv key or an API field. If something is obsolete, stop writing it but keep reading it.
2. **Bump `Compat.DATA_VERSION`** (`core/domain/.../compat/Compat.kt`) when stored or synced data gains something an
   older build would lose when writing it back. That means a new enum value, a new event type, a new top-level backup
   field or a new kv key. Never decrease it.
3. **Breaking changes need a new version and a migration.** Changing the meaning of a field, or removing one, needs
   a new format version: `Compat.BACKUP_FORMAT_VERSION`, `WearPaths.PROTOCOL_VERSION`, or `/v2/...` on the API.
   Readers must keep supporting the old version for at least a year.
4. **The server never breaks old apps.** Existing `/v1` endpoints keep their request and response shapes; new
   behaviour goes in new fields or new paths. `MIN_APP_BUILD` only rises for security or billing problems. Even then,
   account deletion and public content stay open to every build.
5. **Each release adds test fixtures:** `MYOZA_WRITE_FIXTURES=1 ./gradlew :core:domain:test` writes
   `core/domain/src/test/resources/compat/<version>/`. Commit them and never edit old ones. `CompatTest` loads every
   saved version on every build.

## How the app enforces it

| Situation | What happens |
|---|---|
| Older build reads newer data (unknown fields, enum values, event types) | `decodeLenient` drops only the parts it can't represent and keeps the rest. Unknown workout events are skipped during replay; the stored rows are kept. |
| Older build saves a setting or record that a newer build wrote | `KvStore.put` uses `encodePreserving`, so fields this build doesn't know are written back unchanged. |
| Older build syncs with a cloud backup from a newer build (`dataVersion` higher) | It restores what it understands but **never uploads**, so the newer data is not overwritten. A notice asks the user to update this phone. Backups resume after the update. |
| Backup from before the product was renamed | Accepted: format `<name>-backup`, version 1. |
| Phone and watch on different versions | The watch sends its `PeerInfo` in every ping, and the phone sends its own in `TodayPayload`. Each side shows which device to update if the protocols no longer match. Older messages without version info are treated as protocol 1. |
| App below the server's minimum build | The server answers `426 update_required` and the app shows an update notice. Everything stored on the phone keeps working. |
| Newer release available | The server's `/v1/config` lists `latestBuild`/`latestVersion`, and the app shows a dismissible "update available" notice. |

## Release checklist (compatibility)

- [ ] No field, enum value, event type or endpoint was renamed or removed.
- [ ] `DATA_VERSION` bumped if needed (see rule 2).
- [ ] New fixtures written and committed; `CompatTest` and `WearCompatTest` pass.
- [ ] `backend/cloudflare/test/api_test.py` passes, including the version-handshake checks (run `wrangler dev --var MIN_APP_BUILD:5`).
- [ ] `LATEST_APP_BUILD` / `LATEST_APP_VERSION` updated in `wrangler.toml` once the release is live in the store.
- [ ] Mixed versions tested once on real devices (old watch + new phone, and the reverse).
