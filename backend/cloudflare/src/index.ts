import { Env, HttpError, json, preflight } from "./util";
import { caller, requireOwner } from "./auth";
import { respond } from "./ai";
import { me, redeem, verify } from "./billing";
import { feedback, submit, triage } from "./contrib";
import * as admin from "./admin";
import { sweep } from "./ledger";
import * as share from "./share";
import { deleteMe } from "./account";

/** Myoza API (Cloudflare Worker). Every route is authenticated with the user's Firebase ID token unless noted. */
export default {
  async fetch(req: Request, env: Env): Promise<Response> {
    if (req.method === "OPTIONS") return preflight();
    const url = new URL(req.url);
    const path = url.pathname.replace(/\/+$/, "");
    const m = req.method;
    try {
      if (path === "/v1/health") return json({ ok: true, env: env.ENVIRONMENT });
      // Version handshake (public). Apps send X-Myoza-Build; old apps without it are always served (backward compatible).
      const minBuild = Number(env.MIN_APP_BUILD ?? "0") || 0;
      if (path === "/v1/config" && m === "GET") {
        return json({ minBuild, latestBuild: Number(env.LATEST_APP_BUILD ?? "0") || 0, latestVersion: env.LATEST_APP_VERSION ?? null },
          200, { "cache-control": "public, max-age=600" });
      }
      const build = Number(req.headers.get("x-myoza-build") ?? "");
      // Below the minimum: ask for an update, but never block deleting an account or reading public content.
      if (build && build < minBuild && !(path === "/v1/me" && m === "DELETE") && !path.startsWith("/v1/content/"))
        return json({ error: "update_required", minBuild }, 426);
      if (path === "/v1/content/manifest" && m === "GET") {
        const r = await env.DB.prepare("SELECT version, sha256, min_app_version AS minAppVersion, published_at AS publishedAt FROM releases WHERE status = 'PUBLISHED' ORDER BY version DESC LIMIT 1").first();
        return json({ latest: r ?? null }, 200, { "cache-control": "public, max-age=300" });
      }
      if (path === "/v1/content/index" && m === "GET") {
        // All published (not rolled back) releases: the app installs missing ones and removes withdrawn ones.
        const r = await env.DB.prepare("SELECT version, sha256, min_app_version AS minAppVersion FROM releases WHERE status = 'PUBLISHED' ORDER BY version").all();
        return json({ releases: r.results }, 200, { "cache-control": "public, max-age=300" });
      }
      const pkg = path.match(/^\/v1\/content\/releases\/(\d+)$/);
      if (pkg && m === "GET") {
        const r = await env.DB.prepare("SELECT package, sha256 FROM releases WHERE version = ? AND status = 'PUBLISHED'").bind(Number(pkg[1])).first<{ package: string; sha256: string }>();
        if (!r) throw new HttpError(404, "not_found");
        return new Response(r.package, { headers: { "content-type": "application/json", "x-content-sha256": r.sha256, "cache-control": "public, max-age=86400" } });
      }
      if (path === "/v1/feedback" && m === "POST") return await feedback(req, env, await caller(req, env, false));

      const c = (await caller(req, env))!;
      if (path === "/v1/me" && m === "GET") return await me(req, env, c);
      if (path === "/v1/me" && m === "DELETE") return await deleteMe(env, c);
      if (path === "/v1/ai/respond" && m === "POST") return await respond(req, env, c);
      if (path === "/v1/billing/verify" && m === "POST") return await verify(req, env, c);
      if (path === "/v1/promotions/redeem" && m === "POST") return await redeem(req, env, c);
      if (path === "/v1/contributions" && m === "POST") return await submit(req, env, c);
      if (path === "/v1/shares" && m === "POST") return await share.create(req, env, c);
      if (path === "/v1/shares" && m === "GET") return await share.mine(env, c);
      const sh = path.match(/^\/v1\/shares\/([A-Za-z0-9_-]+)$/);
      if (sh && m === "GET") return await share.open(env, c, sh[1]);
      if (sh && m === "DELETE") return await share.revoke(env, c, sh[1]);

      if (path.startsWith("/v1/admin/")) {
        const o = requireOwner(c);
        if (path === "/v1/admin/overview") return await admin.overview(env);
        if (path === "/v1/admin/submissions" && m === "GET") return await admin.listSubmissions(req, env);
        const sub = path.match(/^\/v1\/admin\/submissions\/([\w-]+)$/);
        if (sub && m === "POST") return await admin.actOnSubmission(req, env, o, sub[1]);
        if (path === "/v1/admin/releases" && m === "GET") return await admin.listTable(env, "releases");
        if (path === "/v1/admin/releases" && m === "POST") return await admin.createRelease(req, env, o);
        const rel = path.match(/^\/v1\/admin\/releases\/([\w-]+)\/(publish|rollback)$/);
        if (rel && m === "POST") return await admin.publishRelease(env, o, rel[1], rel[2] === "rollback");
        if (path === "/v1/admin/pricing" && m === "GET") return await admin.getPricing(env);
        if (path === "/v1/admin/pricing" && m === "PUT") return await admin.putPricing(req, env, o);
        if (path === "/v1/admin/promotions" && m === "GET") return await admin.listTable(env, "promotions");
        if (path === "/v1/admin/promotions" && m === "POST") return await admin.upsertPromotion(req, env, o);
        if (path === "/v1/admin/costs" && m === "GET") return await admin.listTable(env, "costs");
        if (path === "/v1/admin/costs" && m === "POST") return await admin.addCost(req, env, o);
        if (path === "/v1/admin/audit") return await admin.listTable(env, "audit");
        if (path === "/v1/admin/feedback") return await admin.listTable(env, "feedback");
        if (path === "/v1/admin/official-index" && m === "POST") return await admin.loadOfficialIndex(req, env, o);
        if (path === "/v1/admin/triage" && m === "POST") return json({ triaged: await triage(env, 20) });
      }
      throw new HttpError(404, "not_found");
    } catch (e) {
      if (e instanceof HttpError) return json({ error: e.code, message: e.message }, e.status);
      console.error(e);
      return json({ error: "internal" }, 500);
    }
  },

  async scheduled(_event: ScheduledEvent, env: Env): Promise<void> {
    await sweep(env);
    await share.purgeExpired(env);
    await triage(env, 8);
  },
};
