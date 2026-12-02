// Myoza owner console. Talks only to api.myoza.app with the owner's Firebase ID token (verified server-side).
const API = "https://api.myoza.app";
firebase.initializeApp({
  apiKey: "__FIREBASE_WEB_API_KEY__", authDomain: "myoza-app.firebaseapp.com", projectId: "myoza-app", appId: "1:553216736728:web:9502d3428a95c00e1b86ad",
});
const auth = firebase.auth();
const $ = (id) => document.getElementById(id);
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const eur = (v) => (v == null ? "–" : "€" + Number(v).toFixed(2));

async function api(method, path, body) {
  const t = await auth.currentUser.getIdToken();
  const r = await fetch(API + path, { method, headers: { authorization: "Bearer " + t, "content-type": "application/json" }, body: body ? JSON.stringify(body) : undefined });
  const j = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(j.error || "HTTP " + r.status);
  return j;
}

$("signin").onclick = async () => {
  $("loginMsg").textContent = "Signing in…";
  try { await auth.signInWithEmailAndPassword($("email").value.trim(), $("password").value); }
  catch (e) { $("loginMsg").textContent = e.message; }
};

auth.onAuthStateChanged(async (u) => {
  if (!u) { $("login").hidden = false; $("tabs").hidden = true; $("who").textContent = ""; document.querySelectorAll(".tab").forEach((t) => (t.hidden = true)); return; }
  $("who").innerHTML = `${esc(u.email)} · <a href="#" id="out" style="color:var(--muted)">sign out</a>`;
  $("out").onclick = (e) => { e.preventDefault(); auth.signOut(); };
  if (!u.emailVerified) {
    $("loginMsg").innerHTML = `Your email is not verified yet. <a href="#" id="verify" style="color:var(--accent)">Send verification email</a>, open the link, then sign in again.`;
    $("verify").onclick = async (e) => { e.preventDefault(); await u.sendEmailVerification(); $("loginMsg").textContent = "Verification email sent."; };
    await auth.signOut(); return;
  }
  try { await api("GET", "/v1/admin/overview"); } catch (e) { $("loginMsg").textContent = e.message === "owner_only" ? "This account is not an owner." : e.message; await auth.signOut(); return; }
  $("login").hidden = true; $("tabs").hidden = false; show("overview");
});

document.querySelectorAll("#tabs button").forEach((b) => (b.onclick = () => show(b.dataset.tab)));
function show(tab) {
  document.querySelectorAll("#tabs button").forEach((b) => b.classList.toggle("on", b.dataset.tab === tab));
  document.querySelectorAll(".tab").forEach((t) => (t.hidden = t.id !== tab));
  ({ overview, submissions, releases, pricing, promotions, costs, feedback, audit })[tab]();
}

async function overview() {
  const o = await api("GET", "/v1/admin/overview");
  const plans = Object.fromEntries((o.plans || []).map((p) => [p.plan, p.n]));
  const capPct = Math.min(100, (o.ai.todayEur / o.ai.dailyCapEur) * 100);
  const sub = (o.submissions || []).reduce((s, r) => s + r.n, 0);
  $("envBadge").textContent = "development";
  $("overview").innerHTML = `
    <div class="kpis">
      <div class="kpi"><small>Accounts</small><b>${(plans.FREE || 0) + (plans.BYOK || 0) + (plans.MANAGED || 0)}</b><small>${plans.MANAGED || 0} managed · ${plans.BYOK || 0} BYOK · ${plans.FREE || 0} free</small></div>
      <div class="kpi"><small>Revenue ${esc(o.month)} (gross / net)</small><b>${eur(o.revenue.grossEur)}</b><small>${eur(o.revenue.netEur)} after VAT & store fees</small></div>
      <div class="kpi"><small>AI cost this month</small><b>${eur(o.ai.costEur)}</b><small>today ${eur(o.ai.todayEur)} of ${eur(o.ai.dailyCapEur)} cap</small><div class="bar"><i style="width:${capPct}%"></i></div></div>
      <div class="kpi"><small>Contribution (net − AI − infra)</small><b>${eur(o.contribution.eur)}</b><small>per subscriber ${eur(o.contribution.perSubscriberEur)}</small></div>
      <div class="kpi"><small>Waiting for review</small><b>${sub}</b><small>submissions in the pipeline</small></div>
    </div>
    <div class="grid2">
      <div class="card"><h2>Unit economics (current parameters)</h2><table>
        <tr><td>Subscription price (incl. VAT)</td><td>${eur(o.unitEconomics.priceEur)}</td></tr>
        <tr><td>Net after VAT & store fee</td><td>${eur(o.unitEconomics.netEur)}</td></tr>
        <tr><td>Operating cost allocation</td><td>${eur(o.unitEconomics.opCostEur)}</td></tr>
        <tr><td>Target contribution</td><td>${eur(o.unitEconomics.targetContributionEur)}</td></tr>
        <tr><th>Monthly AI allowance</th><th>${eur(o.unitEconomics.allowanceEur)}</th></tr></table></div>
      <div class="card"><h2>AI spend by pillar & model</h2><table><tr><th>Pillar</th><th>Model</th><th>Calls</th><th>Cost</th></tr>
        ${(o.ai.byPillarModel || []).map((r) => `<tr><td>${esc(r.pillar)}</td><td>${esc(r.model)}</td><td>${r.calls}</td><td>${eur(r.eur)}</td></tr>`).join("") || `<tr><td colspan=4 class=muted>No calls yet</td></tr>`}</table></div>
      <div class="card"><h2>Usage distribution per user (this month)</h2><table>
        <tr><td>Median</td><td>${eur(o.usageDistributionEur.p50)}</td></tr><tr><td>90th percentile</td><td>${eur(o.usageDistributionEur.p90)}</td></tr>
        <tr><td>99th percentile</td><td>${eur(o.usageDistributionEur.p99)}</td></tr><tr><td>Highest</td><td>${eur(o.usageDistributionEur.max)}</td></tr><tr><td>Users with AI usage</td><td>${o.usageDistributionEur.users}</td></tr></table>
        <p class="muted">Compare the 90th percentile with the allowance to see whether heavy users stay profitable.</p></div>
      <div class="card"><h2>Revenue by type</h2><table><tr><th>Type</th><th>Purchases</th><th>Gross</th></tr>
        ${(o.revenue.byKind || []).map((r) => `<tr><td>${esc(r.kind)}</td><td>${r.n}</td><td>${eur(r.gross)}</td></tr>`).join("") || `<tr><td colspan=3 class=muted>No purchases yet</td></tr>`}</table>
        <p class="muted">Infrastructure costs this month: ${eur(o.infraEur)}. Store purchases are sandbox until the developer accounts exist.</p></div>
    </div>`;
}

async function submissions() {
  const st = $("subStatus").value, kind = $("subKind").value;
  const r = await api("GET", `/v1/admin/submissions?status=${st}${kind ? "&kind=" + kind : ""}`);
  $("subList").innerHTML = r.items.length ? r.items.map((s) => {
    let v = null; try { v = JSON.parse(s.ai_verdict || "null"); } catch {}
    const novelty = v ? `<span class="pill ${v.novelty === "new" ? "ok" : v.novelty === "duplicate" ? "bad" : "acc"}">${esc(v.novelty)}</span>` : "";
    return `<div class="card" data-id="${s.id}">
      <div class="toolbar"><h3 style="margin:0;flex:1">${esc(v?.clean_title || s.title)}</h3>
        <span class="pill">${esc(s.kind)}</span>${novelty}<span class="pill">cluster ${s.cluster_size}</span><span class="pill">${esc(s.locale || "")}</span>
        ${v ? `<span class="pill">relevance ${(v.relevance * 100).toFixed(0)}%</span><span class="pill">quality ${(v.quality * 100).toFixed(0)}%</span>` : ""}</div>
      ${v ? `<p>${esc(v.summary)}</p>${v.issues?.length ? `<p class="muted">Issues: ${v.issues.map(esc).join(" · ")}</p>` : ""}${v.duplicate_of ? `<p class="muted">Looks like: ${esc(v.duplicate_of)}</p>` : ""}` : `<p class="muted">Not triaged yet.</p>`}
      <div class="sub"><div><h3>Submitted</h3><pre>${esc(JSON.stringify(JSON.parse(s.payload), null, 1))}</pre></div>
        <div><h3>AI-cleaned (editable)</h3><textarea rows="10" class="edit">${esc(v?.clean_payload_json ? JSON.stringify(JSON.parse(v.clean_payload_json), null, 1) : JSON.stringify(JSON.parse(s.payload), null, 1))}</textarea></div></div>
      <label>Note<input class="note" value="${esc(s.owner_note || "")}"></label>
      <div class="toolbar">
        <button class="ok" data-a="stage">Approve for next release</button>
        <button data-a="approve">Approve (hold)</button>
        <button data-a="edit">Save edits</button>
        <button class="bad" data-a="reject">Reject</button>
        <button class="bad" data-a="reject" data-cluster="1">Reject whole cluster (${s.cluster_size})</button>
        <button data-a="archive">Archive</button>
      </div></div>`;
  }).join("") : `<div class="card muted">Nothing here.</div>`;
  $("subList").querySelectorAll("button[data-a]").forEach((b) => (b.onclick = async () => {
    const card = b.closest(".card"), id = card.dataset.id;
    const body = { action: b.dataset.a, note: card.querySelector(".note").value, cluster: !!b.dataset.cluster };
    if (b.dataset.a === "edit" || b.dataset.a === "stage") {
      try { body.payload = JSON.parse(card.querySelector(".edit").value); } catch { alert("Edited JSON is not valid"); return; }
      if (b.dataset.a === "stage") await api("POST", `/v1/admin/submissions/${id}`, { action: "edit", payload: body.payload });
    }
    if (b.dataset.a !== "edit") delete body.payload;
    await api("POST", `/v1/admin/submissions/${id}`, body);
    submissions();
  }));
}
$("subRefresh").onclick = submissions; $("subStatus").onchange = submissions; $("subKind").onchange = submissions;
$("runTriage").onclick = async () => { $("runTriage").disabled = true; const r = await api("POST", "/v1/admin/triage", {}); $("runTriage").disabled = false; alert(`Triaged ${r.triaged} submission(s).`); submissions(); };

async function releases() {
  const r = await api("GET", "/v1/admin/releases");
  $("relList").innerHTML = `<div class="card"><h2>Releases</h2><table><tr><th>Version</th><th>Title</th><th>Status</th><th>Created</th><th></th></tr>
    ${r.items.map((x) => `<tr><td>${x.version}</td><td>${esc(x.title)}<div class="muted">${esc(x.notes || "")}</div></td><td><span class="pill ${x.status === "PUBLISHED" ? "ok" : x.status === "ROLLED_BACK" ? "bad" : "acc"}">${x.status}</span></td>
      <td>${new Date(x.created_at).toLocaleString()}</td><td>${x.status === "DRAFT" ? `<button class="ok" data-p="${x.id}">Publish</button>` : x.status === "PUBLISHED" ? `<button class="bad" data-r="${x.id}">Roll back</button>` : ""}</td></tr>`).join("") || `<tr><td colspan=5 class=muted>No releases yet</td></tr>`}</table>
    <p class="muted">Content releases are delivered to apps as signed content packages (no app update needed). Users' own versions are never overwritten.</p></div>`;
  $("relList").querySelectorAll("[data-p]").forEach((b) => (b.onclick = async () => { if (confirm("Publish this release to all users?")) { await api("POST", `/v1/admin/releases/${b.dataset.p}/publish`, {}); releases(); } }));
  $("relList").querySelectorAll("[data-r]").forEach((b) => (b.onclick = async () => { if (confirm("Roll back this release?")) { await api("POST", `/v1/admin/releases/${b.dataset.r}/rollback`, {}); releases(); } }));
}
$("relCreate").onclick = async () => {
  try { const r = await api("POST", "/v1/admin/releases", { title: $("relTitle").value, notes: $("relNotes").value }); $("relMsg").textContent = `Draft v${r.version} with ${r.items} item(s).`; releases(); }
  catch (e) { $("relMsg").textContent = e.message === "nothing_staged" ? "Nothing approved for release yet." : e.message; }
};

const PRICING_FIELDS = [
  ["subscriptionPriceEur", "Subscription price (€ incl. VAT)"], ["storeFeeRate", "Store commission (0.15 = 15%)"], ["defaultVatRate", "Default VAT rate"],
  ["opCostEur", "Operating cost per subscriber (€)"], ["targetContributionEur", "Target contribution per subscriber (€)"], ["usdToEur", "USD → EUR rate"],
  ["dailyGlobalCapEur", "Global AI spend cap per day (€)"], ["dailyUserCapEur", "Per-user AI cap per day (€)"], ["dailyAdminCapEur", "Contribution triage AI per day (€)"], ["perMinute", "Per-user requests per minute"],
];
async function pricing() {
  const { pricing: p } = await api("GET", "/v1/admin/pricing");
  const allowance = (q) => Math.max(0, (q.subscriptionPriceEur / (1 + q.defaultVatRate)) * (1 - q.storeFeeRate) - q.opCostEur - q.targetContributionEur);
  $("pricing").innerHTML = `<div class="card"><h2>Commercial parameters</h2><div class="grid3">
    ${PRICING_FIELDS.map(([k, l]) => `<label>${l}<input data-k="${k}" type="number" step="0.001" value="${p[k]}"></label>`).join("")}</div>
    <label>VAT by country (JSON)<textarea id="vatJson" rows="3">${esc(JSON.stringify(p.vatByCountry))}</textarea></label>
    <label>Credit packs: product id → price incl. VAT (JSON)<textarea id="packsJson" rows="2">${esc(JSON.stringify(p.creditPacks))}</textarea></label>
    <label>Model slots (JSON)<textarea id="slotsJson" rows="2">${esc(JSON.stringify(p.slots))}</textarea></label>
    <label>Model prices, USD per 1M tokens [in, out] (JSON)<textarea id="pricesJson" rows="3">${esc(JSON.stringify(p.modelPrices))}</textarea></label>
    <p id="allowancePreview" class="muted"></p>
    <button id="pSave" class="primary">Save parameters</button> <span class="muted">Changes apply to new billing periods; allowances already granted are never reduced.</span></div>`;
  const read = () => { const q = { ...p }; document.querySelectorAll("#pricing input[data-k]").forEach((i) => (q[i.dataset.k] = Number(i.value))); return q; };
  const preview = () => { const q = read(); $("allowancePreview").textContent = `Monthly AI allowance with these numbers: ${eur(allowance(q))} of provider cost per subscriber (VAT ${q.defaultVatRate * 100}%). A €1.99 credit pack buys ${eur((1.99 / (1 + q.defaultVatRate)) * (1 - q.storeFeeRate))} of AI at cost.`; };
  document.querySelectorAll("#pricing input").forEach((i) => (i.oninput = preview)); preview();
  $("pSave").onclick = async () => {
    const q = read();
    try { q.vatByCountry = JSON.parse($("vatJson").value); q.creditPacks = JSON.parse($("packsJson").value); q.slots = JSON.parse($("slotsJson").value); q.modelPrices = JSON.parse($("pricesJson").value); }
    catch { alert("One of the JSON fields is invalid."); return; }
    const r = await api("PUT", "/v1/admin/pricing", q); alert(`Saved. Allowance now ${eur(r.allowanceEur)}.`);
  };
}

async function promotions() {
  const r = await api("GET", "/v1/admin/promotions");
  const impact = () => { const e = Number($("prEur").value || 0), m = Number($("prMax").value || 0); $("prImpact").textContent = m ? `Worst-case cost if every redemption is fully used: ${eur(e * m)} of AI.` : `Each redemption can cost up to ${eur(e)} of AI. Set a maximum to cap the total.`; };
  ["prEur", "prMax"].forEach((i) => ($(i).oninput = impact)); impact();
  $("prList").innerHTML = `<div class="card"><h2>Promotions</h2><table><tr><th>Name</th><th>Kind</th><th>Credit</th><th>Days</th><th>Redeemed</th><th>Active</th></tr>
    ${r.items.map((x) => `<tr><td>${esc(x.name)}<div class="muted">${x.id}</div></td><td>${x.kind}</td><td>${eur(x.micro / 1e6)}</td><td>${x.days}</td><td>${x.redemptions}${x.max_redemptions ? " / " + x.max_redemptions : ""}</td><td>${x.active ? '<span class="pill ok">on</span>' : '<span class="pill">off</span>'}</td></tr>`).join("") || `<tr><td colspan=6 class=muted>None</td></tr>`}</table></div>`;
}
$("prSave").onclick = async () => {
  await api("POST", "/v1/admin/promotions", { name: $("prName").value, kind: $("prKind").value, eur: Number($("prEur").value), days: Number($("prDays").value), active: $("prActive").checked, maxRedemptions: $("prMax").value ? Number($("prMax").value) : undefined });
  promotions();
};

async function costs() {
  const r = await api("GET", "/v1/admin/costs");
  $("coList").innerHTML = `<div class="card"><table><tr><th>Month</th><th>Label</th><th>Amount</th></tr>${r.items.map((x) => `<tr><td>${x.month}</td><td>${esc(x.label)}</td><td>${eur(x.micro / 1e6)}</td></tr>`).join("") || `<tr><td colspan=3 class=muted>None</td></tr>`}</table></div>`;
}
$("coAdd").onclick = async () => { await api("POST", "/v1/admin/costs", { month: $("coMonth").value, label: $("coLabel").value, eur: Number($("coEur").value) }); costs(); };

async function feedback() {
  const r = await api("GET", "/v1/admin/feedback");
  $("feedback").innerHTML = r.items.map((f) => `<div class="card"><div class="toolbar"><span class="pill acc">${esc(f.category)}</span><span class="pill">${esc(f.app_version || "")}</span><span class="pill">${esc(f.locale || "")}</span><span class="muted">${new Date(f.created_at).toLocaleString()}</span></div>
    <p>${esc(f.original)}</p>${f.prompt ? `<details><summary class="muted">AI implementation prompt</summary><pre>${esc(f.prompt)}</pre></details>` : ""}</div>`).join("") || `<div class="card muted">No feedback yet.</div>`;
}

async function audit() {
  const r = await api("GET", "/v1/admin/audit");
  $("audit").innerHTML = `<div class="card"><table><tr><th>When</th><th>Who</th><th>Action</th><th>Target</th></tr>${r.items.map((a) => `<tr><td>${new Date(a.at).toLocaleString()}</td><td>${esc(a.actor)}</td><td>${esc(a.action)}</td><td>${esc(a.target || "")}</td></tr>`).join("")}</table></div>`;
}
