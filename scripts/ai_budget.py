"""Shared OpenAI helper for owner-side scripts with a hard daily spend cap.

Every call is priced from the returned token usage and appended to ~/.myoza/ai-spend.jsonl.
Before each call the script refuses to run if today's recorded spend (UTC) plus a reservation would exceed
MYOZA_DAILY_CAP_USD (default 16 USD ≈ €15, the owner's testing-phase cap). The key is read from
~/.myoza/secrets.properties (OPENAI_API_KEY) and never printed.
"""
import datetime, json, os, threading, time, urllib.error, urllib.request

HOME = os.path.expanduser("~/.myoza")
LEDGER = os.path.join(HOME, "ai-spend.jsonl")
CAP = float(os.environ.get("MYOZA_DAILY_CAP_USD", "16"))
PRICES = {"gpt-6-luna": (0.10, 0.50), "gpt-6.2-sol": (2.0, 10.0), "gpt-6.2-astra": (5.0, 25.0)}  # USD per 1M in/out
_lock = threading.Lock()
_reserved = 0.0


class BudgetExceeded(RuntimeError):
    pass


def _key():
    for line in open(os.path.join(HOME, "secrets.properties"), encoding="utf-8"):
        if line.startswith("OPENAI_API_KEY="):
            return line.split("=", 1)[1].strip()
    raise RuntimeError("OPENAI_API_KEY missing in ~/.myoza/secrets.properties")


def spent_today():
    today = datetime.datetime.now(datetime.timezone.utc).date().isoformat()
    total = 0.0
    if os.path.exists(LEDGER):
        for line in open(LEDGER, encoding="utf-8"):
            try:
                r = json.loads(line)
                if r["ts"][:10] == today:
                    total += r["usd"]
            except Exception:
                pass
    return total


def call(model, system, user, schema=None, schema_name="out", effort="low", reserve_usd=0.05, purpose="script", timeout=300):
    global _reserved
    with _lock:
        if spent_today() + _reserved + reserve_usd > CAP:
            raise BudgetExceeded(f"daily cap {CAP} USD reached")
        _reserved += reserve_usd
    try:
        body = {"model": model, "store": False, "reasoning": {"effort": effort},
                "input": [{"role": "system", "content": system}, {"role": "user", "content": user}]}
        if schema:
            body["text"] = {"format": {"type": "json_schema", "name": schema_name, "schema": schema, "strict": True}}
        req = urllib.request.Request("https://api.openai.com/v1/responses", json.dumps(body).encode(),
                                     {"Authorization": f"Bearer {_key()}", "Content-Type": "application/json"})
        for attempt in range(5):
            try:
                with urllib.request.urlopen(req, timeout=timeout) as r:
                    res = json.load(r)
                break
            except urllib.error.HTTPError as e:
                if e.code in (429, 500, 502, 503) and attempt < 4:
                    time.sleep(5 * (attempt + 1)); continue
                raise RuntimeError(f"OpenAI HTTP {e.code}: {e.read().decode()[:300]}")
        u = res.get("usage", {})
        pin, pout = PRICES.get(model, (5.0, 25.0))
        usd = u.get("input_tokens", 0) * pin / 1e6 + u.get("output_tokens", 0) * pout / 1e6
        with _lock:
            with open(LEDGER, "a", encoding="utf-8") as f:
                f.write(json.dumps({"ts": datetime.datetime.now(datetime.timezone.utc).isoformat(), "model": model, "purpose": purpose,
                                    "in": u.get("input_tokens", 0), "out": u.get("output_tokens", 0), "usd": round(usd, 6)}) + "\n")
        text = "".join(c.get("text", "") for o in res.get("output", []) if o.get("type") == "message" for c in o.get("content", []))
        return (json.loads(text) if schema else text), usd
    finally:
        with _lock:
            _reserved -= reserve_usd


def check(reserve_usd=0.05):
    """For scripts that call the API themselves: raise before a call that would exceed the daily cap."""
    if spent_today() + _reserved + reserve_usd > CAP:
        raise BudgetExceeded(f"daily cap {CAP} USD reached")


def record(model, purpose, tokens_in, tokens_out):
    """Append a completed call to the shared ledger; returns its USD cost."""
    pin, pout = PRICES.get(model, (5.0, 25.0))
    usd = tokens_in * pin / 1e6 + tokens_out * pout / 1e6
    with _lock:
        with open(LEDGER, "a", encoding="utf-8") as f:
            f.write(json.dumps({"ts": datetime.datetime.now(datetime.timezone.utc).isoformat(), "model": model, "purpose": purpose,
                                "in": tokens_in, "out": tokens_out, "usd": round(usd, 6)}) + "\n")
    return usd


if __name__ == "__main__":
    print(f"spent today: {spent_today():.4f} USD of {CAP} USD cap")
