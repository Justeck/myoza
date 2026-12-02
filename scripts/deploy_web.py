"""Deploys the website (myoza.app), owner console (admin.myoza.app) and content packs (content.myoza.app) to Cloudflare Pages (free plan).

    python -I scripts/deploy_web.py [site|admin|content|all]

Credentials: ~/.myoza/cloudflare.properties (scoped API token). The public Firebase web config (not a secret, but kept
out of git) is read from ~/.myoza/web_firebase_config.json and injected into the console at build time.
"""
import json, os, shutil, subprocess, sys, urllib.request

HOME = os.path.expanduser("~/.myoza")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PROJECTS = {"site": ("myoza-site", "web/site", ["myoza.app", "www.myoza.app"]), "admin": ("myoza-admin", "web/admin", ["admin.myoza.app"]),
            # Official downloadable content (recipe region packs + photos). Built by scripts/build_recipes.py outside git.
            "content": ("myoza-content", os.path.join(HOME, "generated", "content"), ["content.myoza.app"])}


def props():
    d = {}
    for line in open(os.path.join(HOME, "cloudflare.properties"), encoding="utf-8"):
        if "=" in line and not line.startswith("#"):
            k, v = line.strip().split("=", 1); d[k] = v
    return d


def cf(method, path, body=None):
    p = props()
    req = urllib.request.Request("https://api.cloudflare.com/client/v4" + path.replace("{acct}", p["CLOUDFLARE_ACCOUNT_ID"]).replace("{zone}", p["CLOUDFLARE_ZONE_ID"]),
                                 json.dumps(body).encode() if body is not None else None,
                                 {"Authorization": "Bearer " + p["CLOUDFLARE_API_TOKEN"], "Content-Type": "application/json"}, method=method)
    try:
        with urllib.request.urlopen(req) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        return json.loads(e.read().decode() or "{}")


def build(kind):
    name, src, _ = PROJECTS[kind]
    out = os.path.join(HOME, "generated", "web", kind)
    shutil.rmtree(out, ignore_errors=True)
    if kind == "content":
        out = os.path.join(HOME, "generated", "web", "content")
        shutil.rmtree(out, ignore_errors=True)
        shutil.copytree(src, out, ignore=shutil.ignore_patterns("*.tmp"))
        # Packs are versioned via index.json; photos are immutable by id.
        open(os.path.join(out, "_headers"), "w").write(
            "/*\n  X-Content-Type-Options: nosniff\n  Access-Control-Allow-Origin: *\n"
            "/packs/index.json\n  Cache-Control: public, max-age=300\n"
            "/packs/img/*\n  Cache-Control: public, max-age=31536000, immutable\n")
        return name, out
    shutil.copytree(os.path.join(ROOT, src), out)
    if kind == "admin":
        cfg = json.load(open(os.path.join(HOME, "web_firebase_config.json")))
        p = os.path.join(out, "console.js")
        s = open(p, encoding="utf-8").read().replace("__FIREBASE_WEB_API_KEY__", cfg["apiKey"])
        open(p, "w", encoding="utf-8").write(s)
        # Console: no indexing, strict headers.
        open(os.path.join(out, "_headers"), "w").write("/*\n  X-Robots-Tag: noindex, nofollow\n  X-Frame-Options: DENY\n  Referrer-Policy: no-referrer\n  X-Content-Type-Options: nosniff\n")
    else:
        open(os.path.join(out, "_headers"), "w").write("/*\n  X-Content-Type-Options: nosniff\n  Referrer-Policy: strict-origin-when-cross-origin\n")
    return name, out


def deploy(kind):
    name, out = build(kind)
    env = {**os.environ, **props()}
    if not cf("GET", f"/accounts/{{acct}}/pages/projects/{name}").get("success"):
        print(name, "create:", cf("POST", "/accounts/{acct}/pages/projects", {"name": name, "production_branch": "main"}).get("success"))
    npx = "npx.cmd" if os.name == "nt" else "npx"
    r = subprocess.run([npx, "-y", "wrangler@4", "pages", "deploy", out, "--project-name", name, "--branch", "main", "--commit-dirty=true"],
                       env=env, capture_output=True, text=True, encoding="utf-8")
    print(name, "deploy:", "ok" if r.returncode == 0 else r.stderr[-600:])
    for domain in PROJECTS[kind][2]:
        res = cf("POST", f"/accounts/{{acct}}/pages/projects/{name}/domains", {"name": domain})
        if res.get("success") or any("already" in (e.get("message", "").lower()) for e in res.get("errors", [])):
            # DNS: proxied CNAME to the project (apex uses CNAME flattening).
            recs = cf("GET", f"/zones/{{zone}}/dns_records?name={domain}").get("result", [])
            if not recs:
                print(domain, "dns:", cf("POST", "/zones/{zone}/dns_records", {"type": "CNAME", "name": domain, "content": f"{name}.pages.dev", "proxied": True}).get("success"))
            print(domain, "domain: ok")
        else:
            print(domain, "domain:", res.get("errors"))


if __name__ == "__main__":
    which = sys.argv[1] if len(sys.argv) > 1 else "all"
    for k in (["site", "admin", "content"] if which == "all" else [which]):
        deploy(k)
