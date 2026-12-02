# Security policy

## Reporting a vulnerability
Please **do not open a public issue**. Report privately through GitHub's
[security advisory form](../../security/advisories/new) with steps to reproduce, the affected version
and the impact you observed. You will get an acknowledgement within 72 hours.

## Scope and design notes
- **Own API keys** (optional) are encrypted with an Android Keystore AES-GCM key, never logged and
  excluded from backups and cloud sync. Release builds never contain developer keys.
- **Myoza AI**: provider keys exist only as Worker secrets. Every request is authenticated with a Firebase ID
  token, reserved and settled in a server-side ledger, and limited per minute, per user-day and globally.
  Purchases are verified server-side and keyed by purchase token (idempotent); client-side payment state is never trusted.
- **Owner console** access requires a verified email listed in `OWNER_EMAILS`; every admin action is audited.
- **Share links** are 128-bit tokens, open only for signed-in users, expire after 90 days, can be revoked,
  and never carry medications, diaries or body data.
- **Cloud data** (Firebase) is isolated per user by [`firestore.rules`](backend/firebase/firestore.rules);
  feedback is create-only for clients.
- **Progress photos** and their on-device analysis never leave the phone.
- Debug builds allow cleartext traffic only to the local Firebase emulator host.
