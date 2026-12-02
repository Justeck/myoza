-- Private share links (template payloads only; expire after 90 days; revocable).
CREATE TABLE IF NOT EXISTS shares (
  token      TEXT PRIMARY KEY,
  uid        TEXT NOT NULL,
  kind       TEXT NOT NULL,
  title      TEXT NOT NULL,
  payload    TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  opens      INTEGER NOT NULL DEFAULT 0,
  revoked    INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS shares_uid ON shares (uid, created_at);
