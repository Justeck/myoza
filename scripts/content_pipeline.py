"""Grows the recipe catalogue within the daily AI cap, day after day, until every cuisine target is met.

    python -I -u scripts/content_pipeline.py [--days 3]

Each UTC day: generate original recipes (leaving headroom for processing), process them (ingredient matching,
deterministic nutrition, translations), rebuild the region packs and deploy them to content.myoza.app. When the cap
is reached it sleeps until the next UTC day. Spend is recorded in ~/.myoza/ai-spend.jsonl (shared ledger).
"""
import datetime, json, os, subprocess, sys, time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "scripts"))
import ai_budget  # noqa: E402
from generate_recipes import CUISINES, OUT as ORIGINALS  # noqa: E402

GEN_CAP = "13"     # USD of the day's total that generation may use; the rest is left for processing
FULL_CAP = "16"


def missing() -> int:
    total = 0
    for cuisine, target in CUISINES.items():
        p = os.path.join(ORIGINALS, cuisine + ".json")
        have = len(json.load(open(p, encoding="utf-8"))) if os.path.exists(p) else 0
        total += max(0, target - have)
    return total


def run(args, cap):
    env = {**os.environ, "MYOZA_DAILY_CAP_USD": cap, "PYTHONUNBUFFERED": "1"}
    print(time.strftime("%H:%M"), "run", " ".join(args), "cap", cap, flush=True)
    r = subprocess.run([sys.executable, "-I", "-u"] + args, cwd=ROOT, env=env)
    return r.returncode


def sleep_to_next_utc_day():
    now = datetime.datetime.now(datetime.timezone.utc)
    nxt = (now + datetime.timedelta(days=1)).replace(hour=0, minute=5, second=0, microsecond=0)
    secs = (nxt - now).total_seconds()
    print(f"daily cap reached; sleeping {secs / 3600:.1f} h until {nxt.isoformat()}", flush=True)
    time.sleep(secs)


def main():
    days = int(sys.argv[sys.argv.index("--days") + 1]) if "--days" in sys.argv else 3
    for day in range(days):
        need = missing()
        print(f"day {day + 1}: {need} recipes still to generate; spent today {ai_budget.spent_today():.2f} USD", flush=True)
        if need > 0 and ai_budget.spent_today() < float(GEN_CAP) - 0.5:
            run(["scripts/generate_recipes.py", str(need)], GEN_CAP)
        run(["scripts/build_recipes.py"], FULL_CAP)
        run(["scripts/deploy_web.py", "content"], FULL_CAP)
        if missing() == 0:
            print("all cuisine targets met", flush=True)
            break
        sleep_to_next_utc_day()


if __name__ == "__main__":
    main()
