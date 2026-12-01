# Security policy

## Reporting a vulnerability
Please **do not open a public issue**. Report privately through GitHub's
[security advisory form](../../security/advisories/new) with steps to reproduce, the affected version
and the impact you observed. You will get an acknowledgement within 72 hours.

## Scope and design notes
- **API keys** are user-provided, encrypted with an Android Keystore AES-GCM key, never logged and
  excluded from backups and cloud sync. Release builds never contain developer keys.
- **Cloud data** (Firebase) is isolated per user by [`firestore.rules`](backend/firebase/firestore.rules);
  feedback is create-only for clients.
- **Progress photos** and their on-device analysis never leave the phone.
- Debug builds allow cleartext traffic only to the local Firebase emulator host.
