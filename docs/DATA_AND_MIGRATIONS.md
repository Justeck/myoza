# Data, updates and migrations

## Where data lives
- Phone: Room DB `myoza.db` (app-private), machine/progress photos in `files/`. Watch: `myoza-wear.db` (event log + today payload).
- Never in git: `~/.myoza/secrets.properties` (dev API key), `~/.myoza/signing.properties` + `myoza-release.jks` (release key), `~/.myoza/personal-assets/` (personal seed).
- Android Auto Backup to Google Drive is **disabled** for the DB and files (health data); device-to-device transfer is allowed.

## Updating without losing data
1. Keep `applicationId = app.myoza` and sign every build with `~/.myoza/myoza-release.jks` (back this file and `signing.properties` up — losing them means users must uninstall to update).
2. Bump `versionCode` in `app/build.gradle.kts` and `wear/build.gradle.kts` for every release.
3. Install with `adb install -r` (replace) — data is preserved.
4. Debug and release builds have different signatures: switching between them requires uninstall. Use **release** builds on your Samsung devices.

## Schema changes
- Room schemas are exported to `core/data/schemas/app.myoza.data.db.MyozaDatabase/<version>.json` and committed.
- For every version bump: increase `version`, add an `AutoMigration(from, to)` or a `Migration` in `MyozaDatabase.MIGRATIONS`, and add a case to `core/data/src/androidTest/.../MigrationTest.kt`.
- Never use `fallbackToDestructiveMigration`.
- Event JSON (`SessionEvent`) is versionless but tolerant (`ignoreUnknownKeys`); only add optional fields; never rename `@SerialName`s.
- Exercise ids and programme ids are persisted in programmes, events, backups and cloud copies: add, never rename.

## Backups
Settings › Backup & export: `.myoza-backup` (JSON: settings, profile, programme versions, all workout events, machines, measurements, reports, coach memory). API keys are excluded. Restore merges (idempotent).
