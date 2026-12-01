-- Myoza backend schema (Cloudflare D1 / SQLite). Money is stored in micro-euros (1 EUR = 1,000,000) of
-- provider cost unless a column says otherwise. No health data, diaries or credentials are ever stored here.

CREATE TABLE config (
  key TEXT PRIMARY KEY,
  value TEXT NOT NULL,
  updated_by TEXT,
  updated_at INTEGER NOT NULL
);

CREATE TABLE accounts (
  uid TEXT PRIMARY KEY,
  created_at INTEGER NOT NULL,
  country TEXT,
  plan TEXT NOT NULL DEFAULT 'FREE',          -- FREE | BYOK | MANAGED
  blocked INTEGER NOT NULL DEFAULT 0,
  last_seen INTEGER
);

-- What a user may spend (subscription allowance per period, trials, promotional credit, purchased credit).
CREATE TABLE grants (
  id TEXT PRIMARY KEY,
  uid TEXT NOT NULL,
  kind TEXT NOT NULL,                          -- SUBSCRIPTION | CREDITS | TRIAL | PROMO
  micro INTEGER NOT NULL,                      -- AI provider cost covered (micro-EUR)
  period_start INTEGER NOT NULL,
  period_end INTEGER,                          -- NULL = never expires (purchased credits never expire)
  source TEXT NOT NULL,                        -- purchase token, promo id, …
  created_at INTEGER NOT NULL
);
CREATE INDEX grants_uid ON grants(uid);

-- Every AI request (reservation first, then settled with the real cost).
CREATE TABLE usage (
  id TEXT PRIMARY KEY,
  uid TEXT NOT NULL,
  at INTEGER NOT NULL,
  day TEXT NOT NULL,                           -- UTC yyyy-mm-dd
  task TEXT NOT NULL,
  pillar TEXT NOT NULL,                        -- FITNESS | NUTRITION | ADMIN
  provider TEXT NOT NULL,
  model TEXT NOT NULL,
  in_tokens INTEGER NOT NULL DEFAULT 0,
  out_tokens INTEGER NOT NULL DEFAULT 0,
  reserved_micro INTEGER NOT NULL,
  cost_micro INTEGER NOT NULL DEFAULT 0,
  grant_id TEXT,                               -- bucket charged (subscription → trial/promo → credits)
  status TEXT NOT NULL                         -- RESERVED | SETTLED | FAILED | REFUSED
);
CREATE INDEX usage_uid ON usage(uid, at);
CREATE INDEX usage_day ON usage(day);
CREATE INDEX usage_grant ON usage(grant_id);

-- Verified store purchases. purchase_token is UNIQUE: a replayed or duplicated event can never grant twice.
CREATE TABLE purchases (
  purchase_token TEXT PRIMARY KEY,
  uid TEXT NOT NULL,
  platform TEXT NOT NULL,                      -- PLAY | APPSTORE | SANDBOX
  product_id TEXT NOT NULL,
  kind TEXT NOT NULL,                          -- SUBSCRIPTION | CONSUMABLE
  price_micro INTEGER,                         -- customer price incl. VAT (micro-EUR)
  currency TEXT,
  state TEXT NOT NULL,                         -- VERIFIED | REFUNDED | REJECTED
  verified INTEGER NOT NULL,
  raw TEXT,
  created_at INTEGER NOT NULL
);

-- User contributions (templates only — never history, diaries or body data).
CREATE TABLE submissions (
  id TEXT PRIMARY KEY,
  uid TEXT NOT NULL,
  kind TEXT NOT NULL,
  title TEXT NOT NULL,
  payload TEXT NOT NULL,
  hash TEXT NOT NULL,
  origin_id TEXT,
  barcode TEXT,
  locale TEXT,
  app_version TEXT,
  status TEXT NOT NULL DEFAULT 'PENDING',      -- PENDING | TRIAGED | IN_REVIEW | APPROVED | STAGED | PUBLISHED | REJECTED | ARCHIVED
  cluster TEXT,                                -- duplicate cluster key
  ai_verdict TEXT,                             -- JSON from triage (novelty, relevance, cleaned payload, issues)
  owner_note TEXT,
  release_id TEXT,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE UNIQUE INDEX submissions_dedupe ON submissions(uid, hash);
CREATE INDEX submissions_status ON submissions(status, kind);
CREATE INDEX submissions_cluster ON submissions(cluster);

CREATE TABLE feedback (
  id TEXT PRIMARY KEY,
  uid TEXT,
  category TEXT NOT NULL,
  original TEXT NOT NULL,
  prompt TEXT,
  app_version TEXT,
  locale TEXT,
  status TEXT NOT NULL DEFAULT 'NEW',
  created_at INTEGER NOT NULL
);

-- Official content releases (delivered as signed content packages, independent of app updates).
CREATE TABLE releases (
  id TEXT PRIMARY KEY,
  version INTEGER NOT NULL UNIQUE,
  title TEXT NOT NULL,
  notes TEXT,
  status TEXT NOT NULL,                        -- DRAFT | PUBLISHED | ROLLED_BACK
  min_app_version INTEGER NOT NULL DEFAULT 1,
  package TEXT,                                -- JSON content package
  sha256 TEXT,
  created_at INTEGER NOT NULL,
  published_at INTEGER
);

CREATE TABLE promotions (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  kind TEXT NOT NULL,                          -- TRIAL_CREDIT | INTRO_PRICE | BONUS_CREDIT
  micro INTEGER NOT NULL DEFAULT 0,
  days INTEGER NOT NULL DEFAULT 0,
  active INTEGER NOT NULL DEFAULT 0,
  starts_at INTEGER,
  ends_at INTEGER,
  max_redemptions INTEGER,
  redemptions INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL
);
CREATE TABLE redemptions (
  promo_id TEXT NOT NULL,
  uid TEXT NOT NULL,
  device_hash TEXT,
  at INTEGER NOT NULL,
  PRIMARY KEY (promo_id, uid)
);
CREATE UNIQUE INDEX redemptions_device ON redemptions(promo_id, device_hash);

CREATE TABLE audit (
  id TEXT PRIMARY KEY,
  at INTEGER NOT NULL,
  actor TEXT NOT NULL,
  action TEXT NOT NULL,
  target TEXT,
  detail TEXT
);
CREATE INDEX audit_at ON audit(at);

CREATE TABLE costs (                            -- infrastructure / fixed costs entered by the owner
  id TEXT PRIMARY KEY,
  month TEXT NOT NULL,                          -- yyyy-mm
  label TEXT NOT NULL,
  micro INTEGER NOT NULL,
  created_at INTEGER NOT NULL
);

-- Official content index used by triage for duplicate detection (names only; the licensed datasets themselves stay in the app).
CREATE TABLE official_index (
  kind TEXT NOT NULL,
  id TEXT NOT NULL,
  name TEXT NOT NULL,
  fold TEXT NOT NULL,
  PRIMARY KEY (kind, id)
);
CREATE INDEX official_fold ON official_index(kind, fold);
