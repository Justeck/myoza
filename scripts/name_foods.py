"""Gives every food in the bundled database a short everyday name (+ search aliases) in Myoza's 9 languages.

USDA/CoFID names are precise but awkward ("Egg, whole, raw, fresh"). This writes clean names ("Egg (whole, raw)",
"Uovo intero crudo"…) to ~/.myoza/datasets/foods/names/{lang}.json, then re-run scripts/build_foods.py.
Text only, cheapest model, resumable, under the shared daily AI cap.

    python -I scripts/name_foods.py [limit]
"""
import concurrent.futures as cf, json, os, sqlite3, sys, threading
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ai_budget  # noqa: E402

HOME = os.path.expanduser("~/.myoza")
DB = os.path.join(HOME, "generated", "food-assets", "foods", "foods.db")
OUT = os.path.join(HOME, "datasets", "foods", "names")
LANGS = ["en", "it", "fr", "es", "de", "pt", "ru", "zh", "ar"]
MODEL = os.environ.get("MYOZA_NAME_MODEL", "gpt-6-luna")
BATCH = 50
lock = threading.Lock()

SYSTEM = ("You name foods for a food-logging app used worldwide. For each item give the name people would type or say, "
          "short (max 5 words), natural in each language, keeping the distinctions that matter for nutrition (raw/cooked, "
          "dry/cooked pasta, whole/skimmed milk, with/without skin, fried/boiled, brand-free). Put qualifiers in parentheses when "
          "useful, e.g. 'Pasta (dry)', 'Chicken breast (grilled, no skin)'. aliases: up to 2 extra common English search terms "
          "(singular/plural, regional names) — may be empty. Return every food_id unchanged.")


def load(lang):
    p = os.path.join(OUT, f"{lang}.json")
    return json.load(open(p, encoding="utf-8")) if os.path.exists(p) else {}


def save(d, lang):
    os.makedirs(OUT, exist_ok=True)
    tmp = os.path.join(OUT, f"{lang}.json.tmp")
    json.dump(d, open(tmp, "w", encoding="utf-8"), ensure_ascii=False)
    os.replace(tmp, os.path.join(OUT, f"{lang}.json"))


def job(batch):
    props = {"food_id": {"type": "string"}}
    props.update({f"name_{l}": {"type": "string"} for l in LANGS})
    props["aliases_en"] = {"type": "array", "items": {"type": "string"}}
    schema = {"type": "object", "additionalProperties": False, "required": ["items"], "properties": {"items": {"type": "array", "items": {
        "type": "object", "additionalProperties": False, "required": list(props), "properties": props}}}}
    out, usd = ai_budget.call(MODEL, SYSTEM, json.dumps([{"food_id": i, "source_name": n, "group": g} for i, n, g in batch], ensure_ascii=False),
                              schema, "names", purpose="food-names", reserve_usd=0.01)
    return out["items"], usd


def main():
    limit = int(sys.argv[1]) if len(sys.argv) > 1 else 10**9
    rows = sqlite3.connect(DB).execute("SELECT id, name, grp FROM food ORDER BY rank").fetchall()
    names = {l: load(l) for l in LANGS}
    todo = [r for r in rows if r[0] not in names["it"]][:limit]
    print(f"{len(todo)} foods to name ({len(rows)} total)")
    spent = 0.0
    with cf.ThreadPoolExecutor(6) as ex:
        futs = [ex.submit(job, todo[i:i + BATCH]) for i in range(0, len(todo), BATCH)]
        for n, f in enumerate(cf.as_completed(futs)):
            try:
                items, usd = f.result(); spent += usd
                with lock:
                    valid = {b[0] for b in todo}
                    for it in items:
                        fid = it.get("food_id", "")
                        if fid not in valid:
                            continue
                        for l in LANGS:
                            v = it.get(f"name_{l}", "").strip()
                            if v:
                                names[l][fid] = [v] + ([a for a in it.get("aliases_en", []) if a] if l == "en" else [])
                    if n % 10 == 0:
                        for l in LANGS: save(names[l], l)
            except ai_budget.BudgetExceeded as e:
                print("STOP:", e); ex.shutdown(cancel_futures=True); break
            except Exception as e:
                print("batch failed:", str(e)[:160])
    for l in LANGS: save(names[l], l)
    print(f"named: {len(names['it'])}/{len(rows)}  spent {spent:.2f} USD; today {ai_budget.spent_today():.2f} USD")


if __name__ == "__main__":
    main()
