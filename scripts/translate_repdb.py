"""Translates RepDB exercise texts into Myoza's languages and writes a concise "common mistake" per exercise.

Text only (no images are ever sent to an AI model, per the RepDB licence). Output is cached per language in
~/.myoza/datasets/repdb-i18n/{lang}.json (outside git) and is resumable: finished exercises are skipped.

    python -I scripts/translate_repdb.py            # all languages
    python -I scripts/translate_repdb.py it fr      # selected languages
Then re-run scripts/import_repdb.py.
"""
import concurrent.futures as cf, json, os, sys, threading
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ai_budget  # noqa: E402

HOME = os.path.expanduser("~/.myoza")
SRC = os.path.join(HOME, "datasets", "repdb", "free.json")
OUT = os.path.join(HOME, "datasets", "repdb-i18n")
MODEL = os.environ.get("MYOZA_TRANSLATE_MODEL", "gpt-6.2-sol")
FULL = {"it": "Italian", "fr": "French", "pt": "Portuguese (European, neutral enough for Brazil)", "ru": "Russian",
        "zh": "Simplified Chinese", "ar": "Modern Standard Arabic"}
MISTAKE_ONLY = {"de": "German", "es": "Spanish"}
BATCH = 8
lock = threading.Lock()

STYLE = ("You are a professional fitness localiser for the Myoza training app. Translate naturally, the way gym coaches in that "
         "language actually speak. Use the gym terms people use in that country (e.g. Italian: 'lat machine', 'panca piana', "
         "'manubri', 'cavi'). Keep second-person imperative instructions, keep numbers and units, never add or remove steps or "
         "safety advice. Exercise names: concise, as commonly used in gyms in that language; keep well-known English loanwords "
         "where locals use them.")


def load(lang):
    p = os.path.join(OUT, f"{lang}.json")
    return json.load(open(p, encoding="utf-8")) if os.path.exists(p) else {}


def save(lang, d):
    os.makedirs(OUT, exist_ok=True)
    tmp = os.path.join(OUT, f"{lang}.json.tmp")
    json.dump(d, open(tmp, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
    os.replace(tmp, os.path.join(OUT, f"{lang}.json"))


def mistakes(batch):
    schema = {"type": "object", "additionalProperties": False, "required": ["items"], "properties": {"items": {"type": "array", "items": {
        "type": "object", "additionalProperties": False, "required": ["id", "mistake"],
        "properties": {"id": {"type": "string"}, "mistake": {"type": "string"}}}}}}
    user = json.dumps([{"id": e["id"], "name": e["name_en"], "description": e.get("description_en"), "instructions": e.get("instructions_en"),
                        "tips": e.get("tips_en")} for e in batch], ensure_ascii=False)
    out, usd = ai_budget.call(MODEL, "For each exercise, write the single most common technique mistake people make, as one short corrective "
                              "sentence in English (max 16 words), phrased as what goes wrong and the fix, e.g. 'Swinging the torso to "
                              "lift the weight — keep the chest still and move only the elbows.' Be specific to the movement; no generic "
                              "advice. Return every id.", user, schema, "mistakes", purpose="repdb-mistakes", reserve_usd=0.03)
    return {i["id"]: i["mistake"] for i in out["items"]}, usd


def translate(batch, lang, name, en):
    full = lang in FULL
    props = {"id": {"type": "string"}, "mistake": {"type": "string"}}
    if full:
        props.update({"name": {"type": "string"}, "description": {"type": "string"}, "instructions": {"type": "array", "items": {"type": "string"}},
                      "tips": {"type": "array", "items": {"type": "string"}}, "aliases": {"type": "array", "items": {"type": "string"}}})
    schema = {"type": "object", "additionalProperties": False, "required": ["items"], "properties": {"items": {"type": "array", "items": {
        "type": "object", "additionalProperties": False, "required": list(props), "properties": props}}}}
    recs = []
    for e in batch:
        r = {"id": e["id"], "mistake": en[e["id"]]["mistake"]}
        if full:
            r.update({"name": e["name_en"], "description": e.get("description_en") or "", "instructions": e.get("instructions_en") or [],
                      "tips": e.get("tips_en") or []})
        recs.append(r)
    task = (f"Translate every field into {name}. 'aliases': 1-3 other names gym-goers in that language use for the exercise "
            f"(may be empty). Keep array lengths identical. Return every id." if full else f"Translate 'mistake' into {name}. Return every id.")
    out, usd = ai_budget.call(MODEL, STYLE + " " + task, json.dumps(recs, ensure_ascii=False), schema, "tr", purpose=f"repdb-{lang}",
                              reserve_usd=0.12 if full else 0.02)
    return {i["id"]: {k: v for k, v in i.items() if k != "id"} for i in out["items"]}, usd


def run_parallel(jobs, fn, merge, workers=6):
    total = 0.0
    with cf.ThreadPoolExecutor(workers) as ex:
        futs = {ex.submit(fn, *j): j for j in jobs}
        for f in cf.as_completed(futs):
            try:
                res, usd = f.result()
                total += usd
                merge(res)
            except ai_budget.BudgetExceeded as e:
                print("STOP:", e); ex.shutdown(cancel_futures=True); break
            except Exception as e:
                print("batch failed:", str(e)[:200])
    return total


def main():
    ex = json.load(open(SRC, encoding="utf-8"))["exercises"]
    langs = sys.argv[1:] or list(FULL) + list(MISTAKE_ONLY)
    en = load("en")
    todo = [e for e in ex if not en.get(e["id"], {}).get("mistake")]
    def merge_en(res):
        with lock:
            for k, v in res.items(): en.setdefault(k, {})["mistake"] = v
            save("en", en)
    usd = run_parallel([(todo[i:i + 20],) for i in range(0, len(todo), 20)], mistakes, merge_en)
    print(f"en mistakes: {sum(1 for e in ex if en.get(e['id'], {}).get('mistake'))}/{len(ex)}  ({usd:.2f} USD)")
    for lang in langs:
        name = FULL.get(lang) or MISTAKE_ONLY.get(lang)
        d = load(lang)
        need = "name" if lang in FULL else "mistake"
        todo = [e for e in ex if not d.get(e["id"], {}).get(need) and en.get(e["id"], {}).get("mistake")]
        def merge(res, d=d, lang=lang):
            with lock:
                for k, v in res.items(): d[k] = {**d.get(k, {}), **v}
                save(lang, d)
        usd = run_parallel([(todo[i:i + BATCH], lang, name, en) for i in range(0, len(todo), BATCH)], translate, merge)
        print(f"{lang}: {sum(1 for e in ex if d.get(e['id'], {}).get(need))}/{len(ex)}  ({usd:.2f} USD)")
    print(f"spent today: {ai_budget.spent_today():.2f} USD (cap {ai_budget.CAP})")


if __name__ == "__main__":
    main()
