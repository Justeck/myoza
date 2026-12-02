"""End-to-end tests for the Myoza API against `wrangler dev` (local D1, DEV_AUTH identities).

    python -I backend/cloudflare/test/api_test.py [base_url]

Covers: health, entitlement refusal, sandbox purchase → grant, duplicate purchase idempotency, AI gateway with
reservation/settlement (one tiny real call on the cheap model), per-user and global caps, contributions +
duplicate detection, owner-only admin access, release create/publish/manifest, promotion one-per-account.
"""
import json, sys, urllib.error, urllib.request

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8787"
OWNER = {"x-dev-uid": "owner-1", "x-dev-email": "owner@example.test"}
fails = 0


def call(method, path, body=None, who=None):
    h = {"content-type": "application/json", **(who or {})}
    req = urllib.request.Request(BASE + path, json.dumps(body).encode() if body is not None else None, h, method=method)
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            t = r.read().decode()
            return r.status, (json.loads(t) if t.strip().startswith(("{", "[")) else t)
    except urllib.error.HTTPError as e:
        t = e.read().decode()
        return e.code, (json.loads(t) if t.strip().startswith("{") else t)


def check(name, cond, detail=""):
    global fails
    print(("PASS " if cond else "FAIL ") + name + ("" if cond else f"  -> {detail}"))
    if not cond:
        fails += 1


def user(uid):
    return {"x-dev-uid": uid}


import random
U = user(f"u-{random.randint(1, 10**9)}")
U2 = user(f"u-{random.randint(1, 10**9)}")

s, r = call("GET", "/v1/health"); check("health", s == 200 and r.get("ok"), r)
s, r = call("GET", "/v1/me"); check("auth required", s == 401, (s, r))
s, r = call("GET", "/v1/me", who=U); check("free user has no allowance", s == 200 and r["plan"] == "FREE" and r["remainingEur"] == 0, r)
check("offer shows 2.03 allowance", abs(r["offer"]["monthlyAllowanceEur"] - 2.03) < 0.02, r["offer"])

ai_req = {"task": "TEST", "pillar": "FITNESS", "slot": "cheap", "input": [{"role": "user", "content": "Reply with the single word OK."}], "maxOutputTokens": 16}
s, r = call("POST", "/v1/ai/respond", ai_req, U); check("AI refused without allowance (402)", s == 402 and r["error"] == "no_allowance", (s, r))

tok = f"sandbox-{random.randint(1, 10**12)}"
s, r = call("POST", "/v1/billing/verify", {"platform": "SANDBOX", "productId": "myoza_ai_monthly", "purchaseToken": tok, "country": "IT"}, U)
check("sandbox subscription grants allowance", s == 200 and r["plan"] == "MANAGED" and abs(r["remainingEur"] - 2.03) < 0.02, (s, r))
s, r = call("POST", "/v1/billing/verify", {"platform": "SANDBOX", "productId": "myoza_ai_monthly", "purchaseToken": tok}, U)
check("duplicate purchase event does not grant twice", s == 200 and r["duplicate"] and abs(r["remainingEur"] - 2.03) < 0.02, (s, r))
s, r = call("POST", "/v1/billing/verify", {"platform": "SANDBOX", "productId": "myoza_ai_monthly", "purchaseToken": tok}, U2)
check("token cannot be reused by another account", s == 409, (s, r))
s, r = call("POST", "/v1/billing/verify", {"platform": "PLAY", "productId": "myoza_ai_monthly", "purchaseToken": "x" + tok}, U2)
check("real store purchase not trusted until verification configured (501)", s == 501, (s, r))

s, r = call("POST", "/v1/billing/verify", {"platform": "SANDBOX", "productId": "credits_199", "purchaseToken": tok + "-c", "country": "IT"}, U)
check("credit pack adds cost-only credit (1.99 → ~1.39)", s == 200 and abs(r["remainingEur"] - (2.03 + 1.99 / 1.22 * 0.85)) < 0.03, (s, r))

s, r = call("POST", "/v1/ai/respond", ai_req, U)
check("AI call succeeds and is settled", s == 200 and "ok" in r.get("text", "").lower() and r["costEur"] > 0, (s, r))
if s == 200:
    check("remaining reduced by real cost", r["remainingEur"] < 2.03 + 1.39, r)

# caps: set a tiny per-user cap, expect refusal, then restore
s, r = call("PUT", "/v1/admin/pricing", {"dailyUserCapEur": 0.000001}, U); check("pricing is owner-only", s == 403, (s, r))
s, r = call("PUT", "/v1/admin/pricing", {"dailyUserCapEur": 0.000001}, OWNER); check("owner can change pricing", s == 200, (s, r))
s, r = call("POST", "/v1/ai/respond", ai_req, U); check("per-user daily cap enforced before any provider call", s == 429 and r["error"] == "daily_user_cap", (s, r))
s, r = call("PUT", "/v1/admin/pricing", {"dailyUserCapEur": 1.5, "dailyGlobalCapEur": 0.000001}, OWNER)
s, r = call("POST", "/v1/ai/respond", ai_req, U); check("global daily cap enforced", s == 503 and r["error"] == "global_cap_reached", (s, r))
call("PUT", "/v1/admin/pricing", {"dailyGlobalCapEur": 15}, OWNER)

recipe = {"kind": "RECIPE", "title": "Pasta al pomodoro proteica", "payload": {"servings": 2, "ingredients": [{"text": "pasta", "grams": 160}, {"text": "passata", "grams": 300}]}, "locale": "it"}
s, r = call("POST", "/v1/contributions", recipe, U); check("contribution accepted", s == 200 and not r["duplicate"], (s, r))
s, r = call("POST", "/v1/contributions", recipe, U); check("same contribution deduplicated", s == 200 and r["duplicate"], (s, r))
s, r = call("POST", "/v1/contributions", {**recipe, "title": "Pasta pomodoro proteica!"}, U2); check("similar contribution from another user accepted", s == 200, (s, r))
s, r = call("GET", "/v1/admin/submissions?status=PENDING", who=OWNER)
mine = [x for x in r.get("items", []) if x["title"].startswith("Pasta")]
check("owner sees submissions clustered", len(mine) >= 2 and mine[0]["cluster_size"] >= 2, r)
check("reviewer never sees raw uid", all(len(x["uid"]) == 8 for x in mine), mine[:1])
s, r = call("GET", "/v1/admin/submissions?status=PENDING", who=U); check("admin list is owner-only", s == 403, s)
if mine:
    s, r = call("POST", f"/v1/admin/submissions/{mine[0]['id']}", {"action": "stage"}, OWNER); check("stage submission", s == 200, r)
    s, r = call("POST", f"/v1/admin/submissions/{mine[1]['id']}", {"action": "reject", "note": "duplicate", "cluster": False}, OWNER); check("reject duplicate", s == 200, r)
s, r = call("POST", "/v1/admin/releases", {"title": "Test content release"}, OWNER); check("create draft release", s == 200 and r["items"] >= 1, (s, r))
rid, ver = r.get("id"), r.get("version")
s, man = call("GET", "/v1/content/manifest"); before = man.get("latest")
s, r = call("POST", f"/v1/admin/releases/{rid}/publish", {}, OWNER); check("publish release", s == 200, r)
s, man = call("GET", "/v1/content/manifest"); check("manifest shows published version", man["latest"] and man["latest"]["version"] == ver, man)
s, pk = call("GET", f"/v1/content/releases/{ver}"); check("package downloadable", s == 200 and pk["format"] == "myoza-content", pk if s != 200 else "")

s, r = call("POST", "/v1/admin/promotions", {"name": "Trial", "kind": "TRIAL_CREDIT", "eur": 0.5, "days": 14, "active": True}, OWNER)
pid = r.get("id")
s, r = call("POST", "/v1/promotions/redeem", {"promoId": pid, "deviceHash": "dev-A" + tok}, U2); check("trial redeemed", s == 200 and abs(r["remainingEur"] - 0.5) < 0.01, (s, r))
s, r = call("POST", "/v1/promotions/redeem", {"promoId": pid, "deviceHash": "dev-A" + tok}, U2); check("trial once per account", s == 409, (s, r))
s, r = call("POST", "/v1/promotions/redeem", {"promoId": pid, "deviceHash": "dev-A" + tok}, user("u-other-" + tok)); check("trial once per device", s == 409, (s, r))
s, r = call("GET", "/v1/admin/overview", who=OWNER); check("owner overview", s == 200 and "contribution" in r, r)
print(json.dumps({k: r.get(k) for k in ("revenue", "ai", "contribution", "unitEconomics")}, indent=1) if s == 200 else "")
s, r = call("GET", "/v1/admin/audit", who=OWNER); check("audit trail records admin actions", s == 200 and any(a["action"] == "release.publish" for a in r["items"]), "")
# AI triage of pending contributions runs without any user allowance (system budget, ADMIN pillar)
s, r = call("POST", "/v1/contributions", {"kind": "RECIPE", "title": "overnight oats w/ berries!!", "payload": {"title": "overnight oats", "ingredients": [{"text": "oats 60g"}]}}, U2)
s, r = call("POST", "/v1/admin/triage", {}, OWNER); check("triage processes pending submissions", s == 200 and r.get("triaged", 0) >= 1, (s, r))
s, r = call("GET", "/v1/admin/submissions?status=TRIAGED", who=OWNER)
check("triaged submission carries an AI verdict", s == 200 and any(x.get("ai_verdict") for x in r.get("items", [])), str(r)[:300])

# Content index: published releases listed with their hash; a rolled-back release disappears
s, idx = call("GET", "/v1/content/index")
check("content index lists published release", s == 200 and any(r["version"] == ver for r in idx["releases"]), idx)
s, r = call("POST", f"/v1/admin/releases/{rid}/rollback", {}, OWNER); check("rollback release", s == 200, r)
s, idx = call("GET", "/v1/content/index")
check("rolled-back release leaves the index", s == 200 and all(r["version"] != ver for r in idx["releases"]), idx)

# Private share links
s, r = call("POST", "/v1/shares", {"kind": "RECIPE", "title": "Protein pancakes", "payload": {"id": "r1", "title": "Protein pancakes"}}, U)
check("create share link", s == 200 and r["url"].startswith("https://myoza.app/s/") and len(r["token"]) == 22, (s, r))
tok_s = r.get("token", "x" * 22)
s, r = call("GET", f"/v1/shares/{tok_s}", who=U2); check("recipient opens share", s == 200 and r["payload"]["id"] == "r1" and r["mine"] is False, (s, r))
s, r = call("GET", f"/v1/shares/{tok_s}"); check("share needs sign-in", s == 401, s)
s, r = call("POST", "/v1/shares", {"kind": "MEDICATION", "title": "x", "payload": {}}, U); check("medications cannot be shared", s == 400, s)
s, r = call("DELETE", f"/v1/shares/{tok_s}", who=U2); check("only the owner can revoke", s == 404, s)
s, r = call("GET", "/v1/shares", who=U); check("owner lists own links", s == 200 and any(x["token"] == tok_s and x["opens"] == 1 for x in r["shares"]), r)
s, r = call("DELETE", f"/v1/shares/{tok_s}", who=U); check("owner revokes", s == 200, s)
s, r = call("GET", f"/v1/shares/{tok_s}", who=U2); check("revoked link is gone", s == 404, s)
s, r = call("GET", "/v1/shares/AAAAAAAAAAAAAAAAAAAAAA", who=U2); check("unknown token 404", s == 404, s)

# Account deletion: share links removed, records unlinked
D = user(f"u-del-{random.randint(1, 10**9)}")
s, r = call("POST", "/v1/shares", {"kind": "RECIPE", "title": "Temp", "payload": {"id": "t"}}, D); tok_d = r.get("token", "")
s, r = call("DELETE", "/v1/me", who=D); check("account deletion succeeds", s == 200, (s, r))
s, r = call("GET", f"/v1/shares/{tok_d}", who=U2); check("deleted account's share links are gone", s == 404, s)
s, r = call("GET", "/v1/shares", who=D); check("deleted account lists no links", s == 200 and r["shares"] == [], r)

# Version handshake (docs/COMPATIBILITY.md). Run wrangler dev with --var MIN_APP_BUILD:5 to exercise the refusal.
s, cfg = call("GET", "/v1/config"); check("config lists min and latest build", s == 200 and "minBuild" in cfg and "latestBuild" in cfg, cfg)
mb = cfg.get("minBuild", 0) if isinstance(cfg, dict) else 0
V = user(f"u-ver-{random.randint(1, 10**9)}")
s, r = call("GET", "/v1/me", who=V); check("client without a version header is still served", s == 200, (s, r))
s, r = call("GET", "/v1/me", who={**V, "x-myoza-build": str(max(mb, 1))}); check("current build is served", s == 200, (s, r))
if mb > 1:
    old = {**V, "x-myoza-build": str(mb - 1)}
    s, r = call("GET", "/v1/me", who=old); check("build below minimum gets 426 update_required", s == 426 and r.get("error") == "update_required" and r.get("minBuild") == mb, (s, r))
    s, r = call("GET", "/v1/content/index", who=old); check("old build can still read public content", s == 200, s)
    s, r = call("DELETE", "/v1/me", who=old); check("old build can always delete its account", s == 200, (s, r))
else:
    print("SKIP minimum-build refusal (MIN_APP_BUILD <= 1)")

print(f"\n{'ALL PASSED' if fails == 0 else str(fails) + ' FAILED'}")
sys.exit(1 if fails else 0)
