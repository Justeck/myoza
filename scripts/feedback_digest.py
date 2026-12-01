"""Feedback digest for the Myoza developer.

Pulls every suggestion users sent from the app (Firestore `feedback` collection) and writes a Markdown
digest with, for each item, the user's original words and an implementation-ready prompt you can paste
straight into an AI coding agent. Items that arrived without a prompt (user had no AI key) get one here,
and the whole set is grouped into themes with a combined prompt per theme (most-requested first).

    python -I scripts/feedback_digest.py                 # production (needs credentials, see below)
    python -I scripts/feedback_digest.py --emulator      # local Firebase emulator (demo-myoza)
    python -I scripts/feedback_digest.py --since 2026-12-01 --out ~/.myoza/feedback

Credentials (production): the Firebase CLI login on this PC (`npx firebase-tools login`) is used
automatically; otherwise `gcloud auth application-default login`, or set
GOOGLE_APPLICATION_CREDENTIALS to a service-account JSON with Firestore read access. Project id comes
from ~/.myoza/firebase.properties (projectId=...). The AI step uses OPENAI_API_KEY from
~/.myoza/secrets.properties (never printed). Output goes outside the repo (user data).
"""
import argparse, datetime, json, os, subprocess, sys, urllib.parse, urllib.request

HOME = os.path.expanduser("~/.myoza")


def props(name):
    d = {}
    p = os.path.join(HOME, name)
    if os.path.exists(p):
        for line in open(p, encoding="utf-8"):
            if "=" in line and not line.strip().startswith("#"):
                k, v = line.split("=", 1)
                d[k.strip()] = v.strip()
    return d


def firebase_cli_token():
    """Uses the session from `npx firebase-tools login` (same machine) if present."""
    p = os.path.expanduser("~/.config/configstore/firebase-tools.json")
    rt = json.load(open(p))["tokens"]["refresh_token"]
    # Public installed-app client of firebase-tools (shipped in its source; not a secret).
    data = urllib.parse.urlencode({"client_id": "563584335869-fgrhgmd47bqnekij5i8b5pr03ho849e6.apps.googleusercontent.com",
                                   "client_secret": "j9iVZfS8kkCEFUPaAeJV0sAi", "refresh_token": rt, "grant_type": "refresh_token"}).encode()
    return json.load(urllib.request.urlopen("https://oauth2.googleapis.com/token", data))["access_token"]


def token():
    try:
        return firebase_cli_token()
    except Exception:
        pass
    try:
        import google.auth, google.auth.transport.requests  # optional dependency
        creds, _ = google.auth.default(scopes=["https://www.googleapis.com/auth/datastore"])
        creds.refresh(google.auth.transport.requests.Request())
        return creds.token
    except Exception:
        return subprocess.check_output(["gcloud", "auth", "application-default", "print-access-token"], text=True, shell=os.name == "nt").strip()


def fetch(project, emulator):
    base = (f"http://localhost:8080" if emulator else "https://firestore.googleapis.com") + f"/v1/projects/{project}/databases/(default)/documents/feedback?pageSize=300"
    headers = {"Authorization": "Bearer owner"} if emulator else {"Authorization": f"Bearer {token()}", "x-goog-user-project": project}
    out, page = [], None
    while True:
        url = base + (f"&pageToken={page}" if page else "")
        with urllib.request.urlopen(urllib.request.Request(url, headers=headers)) as r:
            data = json.load(r)
        for d in data.get("documents", []):
            f = d.get("fields", {})
            val = lambda k: next(iter(f.get(k, {}).values()), None)
            out.append({k: val(k) for k in ("id", "original", "category", "prompt", "createdAt", "appVersion", "locale", "device", "uid")})
        page = data.get("nextPageToken")
        if not page:
            return out


def ai(messages, key, model="gpt-6.2-sol"):
    body = {"model": model, "input": messages, "store": False, "reasoning": {"effort": "medium"}}
    req = urllib.request.Request("https://api.openai.com/v1/responses", json.dumps(body).encode(), {"Authorization": f"Bearer {key}", "Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=300) as r:
        res = json.load(r)
    return "".join(c.get("text", "") for o in res.get("output", []) if o.get("type") == "message" for c in o.get("content", []))


CONTEXT = ("App: Myoza — Android phone app (Kotlin, Jetpack Compose, Room) + Wear OS app; local-first AI fitness coach "
           "(guided workouts, progression engine, AI reports/chat, gym-plan import, offline queue, Firebase accounts). "
           "Repo conventions: see AGENTS.md (golden rules, strings in res/values, translate script, tests).")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--emulator", action="store_true")
    ap.add_argument("--since", help="YYYY-MM-DD")
    ap.add_argument("--out", default=os.path.join(HOME, "feedback"))
    ap.add_argument("--no-ai", action="store_true")
    a = ap.parse_args()
    project = "demo-myoza" if a.emulator else props("firebase.properties").get("projectId")
    if not project:
        sys.exit("No projectId in ~/.myoza/firebase.properties (or use --emulator)")
    items = fetch(project, a.emulator)
    if a.since:
        cut = datetime.datetime.fromisoformat(a.since).timestamp() * 1000
        items = [i for i in items if int(i.get("createdAt") or 0) >= cut]
    items.sort(key=lambda i: int(i.get("createdAt") or 0), reverse=True)
    key = props("secrets.properties").get("OPENAI_API_KEY")
    use_ai = key and not a.no_ai and items

    if use_ai:
        for i in items:
            if not i.get("prompt"):
                i["prompt"] = ai([{"role": "system", "content": "Turn app feedback into a precise, implementation-ready prompt for an AI coding agent. English. Sections: Goal · Context · Required behaviour · Acceptance criteria · Open questions. Do not invent requirements."},
                                  {"role": "user", "content": f"{CONTEXT}\nCategory: {i.get('category')}\nFeedback:\n\"\"\"{i.get('original')}\"\"\""}], key, "gpt-6-luna")
        themes = ai([{"role": "system", "content": "You are a product lead. Group user feedback into themes, rank by how many users asked (then impact), and for each theme write ONE combined implementation-ready prompt for an AI coding agent. Markdown: '## <rank>. <theme> (<n> requests)' then 'Why it matters', 'Requests' (feedback ids), and a fenced ```prompt block."},
                     {"role": "user", "content": CONTEXT + "\n\nFEEDBACK:\n" + json.dumps([{k: i.get(k) for k in ("id", "category", "original")} for i in items], ensure_ascii=False)}], key)
    else:
        themes = "_AI grouping skipped (no key or --no-ai)._"

    os.makedirs(a.out, exist_ok=True)
    path = os.path.join(a.out, f"feedback-{datetime.date.today()}.md")
    with open(path, "w", encoding="utf-8") as f:
        f.write(f"# Myoza feedback digest — {datetime.date.today()}\n\n{len(items)} item(s) from project `{project}`.\n\n# Themes (most requested first)\n\n{themes}\n\n# All feedback\n\n")
        for i in items:
            when = datetime.datetime.fromtimestamp(int(i.get("createdAt") or 0) / 1000).strftime("%Y-%m-%d %H:%M")
            f.write(f"## {i.get('category', '').title()} · {when} · v{i.get('appVersion')} · {i.get('locale')}\n\n**Original:**\n\n> " + (i.get("original") or "").replace("\n", "\n> ") +
                    f"\n\n**Prompt:**\n\n```prompt\n{i.get('prompt') or '(none)'}\n```\n\n<sub>id {i.get('id')} · {i.get('device')}</sub>\n\n")
    print(f"Wrote {path} ({len(items)} items)")


if __name__ == "__main__":
    main()
