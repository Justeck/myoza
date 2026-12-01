# Backend foundation (not deployed)

Goal: accounts, cloud backup/sync, AI proxy, remote MCP and subscriptions — without changing the local-first core.

## Proposed stack
Supabase (Postgres + Auth + Row Level Security + Edge Functions) for the first commercial phase; the schema is plain Postgres so it can move to any provider.

## Sync model
The workout log is already an append-only event stream with globally unique ids, so cloud sync is "upload new events, download events from other devices" per user — no merge logic beyond what `SessionReducer` already does. Programme versions, measurements and machines sync as versioned rows (last-writer-wins by `updated_at`, versions never deleted).

## AI proxy
An Edge Function holds provider keys server-side, enforces per-user quotas from the subscription tier, and forwards the same structured requests that `AiService` builds today (swap `AiClient` for a `ProxyClient`).

## Schema
See `backend/supabase/migrations/0001_init.sql` (tables: profiles, devices, session_events, programme_versions, measurements, machines, reports, entitlements; RLS: `user_id = auth.uid()`).

## Scale notes
Event rows are small (~0.5 KB); 1M users × 4 workouts × ~60 events/week ≈ 240M rows/week → partition `session_events` by month and archive completed sessions into compacted summaries. Not load-tested — capacity claims require testing.
