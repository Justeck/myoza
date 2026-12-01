-- Myoza cloud foundation (NOT deployed). Postgres / Supabase.
create table profiles (
  user_id uuid primary key references auth.users on delete cascade,
  profile jsonb not null default '{}'::jsonb,
  settings jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now()
);
create table devices (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users on delete cascade,
  kind text not null check (kind in ('phone','watch','web')),
  label text, last_seen timestamptz
);
create table session_events (
  event_id uuid primary key,
  user_id uuid not null references auth.users on delete cascade,
  session_id uuid not null,
  lamport bigint not null,
  origin text not null,
  at timestamptz not null,
  body jsonb not null,
  received_at timestamptz not null default now()
);
create index on session_events (user_id, session_id);
create index on session_events (user_id, received_at);
create table programme_versions (
  id bigserial primary key,
  user_id uuid not null references auth.users on delete cascade,
  programme_id text not null, version int not null,
  body jsonb not null, source text not null, summary text, rationale text,
  active boolean not null default false, created_at timestamptz not null default now(),
  unique (user_id, programme_id, version)
);
create table measurements (
  id uuid primary key, user_id uuid not null references auth.users on delete cascade,
  taken_at timestamptz not null, kind text not null, value double precision not null,
  custom_label text, scale_profile_id text, source text, group_id uuid, updated_at timestamptz not null default now()
);
create table machines (
  id text not null, user_id uuid not null references auth.users on delete cascade,
  body jsonb not null, updated_at timestamptz not null default now(), primary key (user_id, id)
);
create table reports (
  id uuid primary key, user_id uuid not null references auth.users on delete cascade,
  type text not null, ref_id text not null, body jsonb not null, created_at timestamptz not null default now()
);
create table entitlements (
  user_id uuid primary key references auth.users on delete cascade,
  tier text not null default 'free', ai_monthly_quota_usd numeric, renews_at timestamptz
);
do $$ declare t text; begin
  foreach t in array array['profiles','devices','session_events','programme_versions','measurements','machines','reports','entitlements'] loop
    execute format('alter table %I enable row level security', t);
    execute format('create policy own_rows on %I for all using (user_id = auth.uid()) with check (user_id = auth.uid())', t);
  end loop;
end $$;
