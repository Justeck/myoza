"""Builds Myoza recipe packs (downloadable by region, never bundled in the app).

Sources (in ~/.myoza/datasets/recipes/, outside git):
  focus/focus-recipes.json   Focus Recipes v1.0 — CC BY 4.0 (credit: "Focus Recipes v1.0 (2026), Focus, focusathletics.app")
  originals/*.json           Myoza original recipes (scripts/generate_recipes.py), owner-reviewed before release

Per recipe: every ingredient line is matched to the bundled food database (local search gives candidates, one cheap AI
call picks the candidate and estimates grams), nutrition is computed from the food data (never invented), cross-checked
against the source's own numbers, translated into the 9 app languages, and the photo resized.

Output: ~/.myoza/generated/content/packs/  (index.json, <pack>/pack.json, img/<id>.webp) → scripts/deploy_content.py

    python -I scripts/build_recipes.py [--limit N] [--no-ai]
"""
import argparse, concurrent.futures as cf, io, json, os, re, sqlite3, sys, threading, unicodedata, urllib.request
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ai_budget  # noqa: E402

HOME = os.path.expanduser("~/.myoza")
SRC = os.path.join(HOME, "datasets", "recipes")
CACHE = os.path.join(SRC, "processed")
FOODS = os.path.join(HOME, "generated", "food-assets", "foods", "foods.db")
OUT = os.path.join(HOME, "generated", "content", "packs")
LANGS = ["en", "it", "fr", "es", "de", "pt", "ru", "zh", "ar"]
MODEL = os.environ.get("MYOZA_RECIPE_MODEL", "gpt-6-luna")
lock = threading.Lock()

PACKS = {
    "italian": ("Italian", {"italian"}),
    "mediterranean": ("Mediterranean & Middle East", {"greek", "spanish", "middle_eastern", "moroccan", "turkish", "lebanese", "french", "portuguese", "west_african", "north_african"}),
    "americas": ("The Americas", {"american", "mexican", "canadian", "colombian", "peruvian", "brazilian", "argentine", "venezuelan", "puerto_rican", "ecuadorian",
                                   "chilean", "cuban", "dominican", "bolivian", "costa_rican", "jamaican", "guatemalan", "salvadoran", "paraguayan", "honduran",
                                   "uruguayan", "nicaraguan", "panamanian", "trinidadian", "haitian", "caribbean"}),
    "asian": ("Asian", {"japanese", "chinese", "indian", "korean", "vietnamese", "thai", "indonesian", "filipino", "pakistani", "malaysian", "sri_lankan", "bangladeshi"}),
    "african": ("African", {"west_african", "east_african", "south_african", "north_african", "moroccan", "ethiopian", "nigerian"}),
    "european": ("European", {"french", "german", "british", "irish", "polish", "nordic", "dutch", "belgian", "austrian", "swiss", "hungarian", "russian", "ukrainian"}),
}
PACK_TITLES = {
    "italian": {"it": "Italiana", "fr": "Italienne", "es": "Italiana", "de": "Italienisch", "pt": "Italiana", "ru": "Итальянская", "zh": "意大利菜", "ar": "إيطالي"},
    "mediterranean": {"it": "Mediterranea e Medio Oriente", "fr": "Méditerranée et Moyen-Orient", "es": "Mediterránea y Oriente Medio", "de": "Mittelmeer & Naher Osten", "pt": "Mediterrânica e Médio Oriente", "ru": "Средиземноморская и ближневосточная", "zh": "地中海与中东", "ar": "متوسطي وشرق أوسطي"},
    "americas": {"it": "Le Americhe", "fr": "Les Amériques", "es": "Las Américas", "de": "Amerika", "pt": "As Américas", "ru": "Америка", "zh": "美洲", "ar": "الأمريكتان"},
    "asian": {"it": "Asiatica", "fr": "Asiatique", "es": "Asiática", "de": "Asiatisch", "pt": "Asiática", "ru": "Азиатская", "zh": "亚洲菜", "ar": "آسيوي"},
    "european": {"it": "Europea", "fr": "Européenne", "es": "Europea", "de": "Europäisch", "pt": "Europeia", "ru": "Европейская", "zh": "欧洲菜", "ar": "أوروبي"},
    "african": {"it": "Africana", "fr": "Africaine", "es": "Africana", "de": "Afrikanisch", "pt": "Africana", "ru": "Африканская", "zh": "非洲菜", "ar": "أفريقي"},
    "world": {"it": "Mondo (tutte)", "fr": "Monde (toutes)", "es": "Mundo (todas)", "de": "Welt (alle)", "pt": "Mundo (todas)", "ru": "Весь мир (все)", "zh": "全世界（全部）", "ar": "العالم (الكل)"},
}
MEALS = {"breakfast": "BREAKFAST", "lunch": "LUNCH", "dinner": "DINNER", "snacks": "SNACK", "desserts": "DESSERT", "shakes": "SNACK"}
ALLERGENS = ["gluten", "crustaceans", "eggs", "fish", "peanuts", "soy", "milk", "nuts", "celery", "mustard", "sesame", "sulphites", "lupin", "molluscs"]


def fold(s):
    return "".join(c for c in unicodedata.normalize("NFD", s.lower()) if unicodedata.category(c) != "Mn")


class Foods:
    def __init__(self):
        self.db = sqlite3.connect(FOODS, check_same_thread=False)
        self.lock = threading.Lock()

    def search(self, text, k=8):
        with self.lock:
            return self._search(text, k)

    def _search(self, text, k=8):
        words = [w for w in re.split(r"[^a-z0-9]+", fold(text)) if len(w) > 2][:4]
        if not words:
            return []
        clause = " AND ".join("(n.fold LIKE ? OR n.fold LIKE ?)" for _ in words)
        args = [x for w in words for x in (f"{w}%", f"% {w}%")]
        rows = self.db.execute(f"""SELECT f.id, (SELECT name FROM food_name WHERE food_id=f.id AND lang='en' LIMIT 1), f.name, f.kcal, f.rank
            FROM food_name n JOIN food f ON f.id=n.food_id WHERE n.lang IN ('en','src') AND {clause} GROUP BY f.id ORDER BY f.rank LIMIT ?""", args + [k]).fetchall()
        out = [{"food_id": r[0], "name": r[1] or r[2], "source_name": r[2], "kcal100": r[3]} for r in rows]
        if len(out) < k and len(words) > 1:   # relax: each significant word on its own (longest first)
            seen = {o["food_id"] for o in out}
            for w in sorted((w for w in words if w not in ("raw", "cooked", "fresh", "frozen", "dried", "canned", "large", "small", "medium")), key=len, reverse=True):
                for o in self._search(w, 4):
                    if o["food_id"] not in seen and len(out) < k + 4:
                        out.append(o); seen.add(o["food_id"])
        return out[:k + 4]

    def nutrients(self, fid):
        with self.lock:
            r = self.db.execute("SELECT n FROM food WHERE id=?", (fid,)).fetchone()
        return json.loads(r[0]) if r else None


def match_recipe(foods, rid, lines, servings):
    """One cheap AI call: pick the best candidate food for each line and estimate grams for the whole recipe."""
    cands = [{"line": l, "candidates": foods.search(l.split(":")[0])} for l in lines]
    schema = {"type": "object", "additionalProperties": False, "required": ["items", "allergens"], "properties": {
        "items": {"type": "array", "items": {"type": "object", "additionalProperties": False, "required": ["line_index", "candidate", "grams"],
                                              "properties": {"line_index": {"type": "integer"}, "candidate": {"type": "integer"}, "grams": {"type": "number"}}}},
        "allergens": {"type": "array", "items": {"type": "string", "enum": ALLERGENS}}}}
    system = ("Match each recipe ingredient line to the most appropriate candidate food (as used in the recipe: raw vs cooked, dry pasta vs cooked) "
              "and estimate the grams for the WHOLE recipe from the quantity (use standard weights: 1 medium banana 118 g, 1 large egg 50 g, 1 tbsp oil 13.5 g, "
              "1 scoop protein powder 30 g, 1 cup cooked rice 158 g…). 'candidate' is the 0-based index in that line's candidates list; use -1 only if none is a reasonable match (prefer a close generic match, e.g. any raw tomato for 'tomato'). Water and salt "
              "to taste: grams 0 unless specified. Also list the EU allergens the recipe contains. Return one item per line_index.")
    payload = [{"line_index": i, "line": c["line"], "candidates": [{"index": j, "name": x["name"], "source_name": x["source_name"], "kcal100": x["kcal100"]} for j, x in enumerate(c["candidates"])]} for i, c in enumerate(cands)]
    out, usd = ai_budget.call(MODEL, system, json.dumps({"servings": servings, "lines": payload}, ensure_ascii=False),
                              schema, "match", purpose="recipe-match", reserve_usd=0.01)
    res = []
    for it in out["items"]:
        i = it["line_index"]
        if i < 0 or i >= len(lines):
            continue
        j = it["candidate"]
        fid = cands[i]["candidates"][j]["food_id"] if 0 <= j < len(cands[i]["candidates"]) else None
        res.append({"i": i, "food_id": fid, "grams": max(0.0, float(it["grams"]))})
    return res, sorted(set(out["allergens"]))


def translate(recipe, langs):
    props = {f"{f}_{l}": ({"type": "string"} if f in ("title", "description") else {"type": "array", "items": {"type": "string"}})
             for l in langs for f in ("title", "description", "ingredients", "steps")}
    schema = {"type": "object", "additionalProperties": False, "required": list(props), "properties": props}
    system = ("Translate this recipe naturally for home cooks in each language (title short and appetising; keep quantities and units, "
              "convert nothing). Keep array lengths identical. Use common local names for ingredients.")
    out, _ = ai_budget.call(MODEL, system, json.dumps({k: recipe[k] for k in ("title", "description", "ingredients", "steps")}, ensure_ascii=False),
                            schema, "tr", purpose="recipe-translate", reserve_usd=0.02, effort="low")
    return out


def load_focus():
    p = os.path.join(SRC, "focus", "focus-recipes.json")
    if not os.path.exists(p):
        return []
    d = json.load(open(p, encoding="utf-8"))
    out = []
    for r in d["recipes"]:
        out.append({
            "id": "focus-" + r["slug_en"], "source": "focus", "title": r["title_en"], "description": r.get("description_en", ""),
            "ingredients": r["ingredients_en"], "steps": r["steps_en"], "servings": r["servings"], "prepMin": r.get("prep_minutes"), "cookMin": r.get("cook_minutes"),
            "cuisine": r["cuisine"], "mealTypes": sorted({MEALS[c] for c in r["categories"] if c in MEALS}),
            "tags": sorted(c for c in r["categories"] if c not in MEALS), "diets": sorted(r.get("dietary", [])), "image": r.get("image"),
            "source_macros": {"kcal": r["kcal"], "protein": r["protein_g"], "carbs": r["carbs_g"], "fat": r["fat_g"]},
            "es": {"title": r["title_es"], "description": r.get("description_es", ""), "ingredients": r["ingredients_es"], "steps": r["steps_es"]},
        })
    return out


def load_originals():
    out = []
    d = os.path.join(SRC, "originals")
    if os.path.isdir(d):
        for f in sorted(os.listdir(d)):
            if f.endswith(".json"):
                out += json.load(open(os.path.join(d, f), encoding="utf-8"))
    return out


def process(foods, r, no_ai):
    cpath = os.path.join(CACHE, r["id"] + ".json")
    if os.path.exists(cpath):
        return json.load(open(cpath, encoding="utf-8"))
    if no_ai:
        return None
    matched, allergens = match_recipe(foods, r["id"], r["ingredients"], r["servings"])
    total, unresolved, ings = {}, [], []
    for i, line in enumerate(r["ingredients"]):
        m = next((x for x in matched if x["i"] == i), None)
        n = foods.nutrients(m["food_id"]) if m and m["food_id"] else None
        if n and m["grams"] > 0:
            for k, v in n.items():
                total[k] = total.get(k, 0.0) + v * m["grams"] / 100.0
        elif not m or m["grams"] > 0:
            unresolved.append(line)
        ings.append({"foodId": m["food_id"] if m else None, "text": line, "grams": round(m["grams"], 1) if m else None})
    per = {k: round(v / max(r["servings"], 0.1), 1) for k, v in total.items()}
    src = r.get("source_macros")
    deviation = abs(per.get("kcal", 0) - src["kcal"]) / max(src["kcal"], 1) if src else None
    tr = translate(r, [l for l in LANGS if l not in ("en", "es")]) if r["source"] == "focus" else translate(r, [l for l in LANGS if l != "en"])
    res = {"r": r, "ingredients": ings, "perServing": per, "unresolved": unresolved, "allergens": allergens, "deviation": deviation, "tr": tr}
    os.makedirs(CACHE, exist_ok=True)
    json.dump(res, open(cpath, "w", encoding="utf-8"), ensure_ascii=False)
    return res


def fetch_image(url, rid):
    from PIL import Image
    p = os.path.join(OUT, "img", rid + ".webp")
    if os.path.exists(p):
        return True
    try:
        data = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "Myoza content builder"}), timeout=60).read()
        im = Image.open(io.BytesIO(data)).convert("RGB")
        im.thumbnail((720, 720))
        os.makedirs(os.path.dirname(p), exist_ok=True)
        im.save(p, "WEBP", quality=78)
        return True
    except Exception as e:
        print("image failed", rid, str(e)[:80])
        return False


def to_recipe(res, pack):
    r, tr = res["r"], res["tr"]
    titles = {"en": r["title"]}; steps = {"en": r["steps"]}
    if r["source"] == "focus":
        titles["es"] = r["es"]["title"]; steps["es"] = r["es"]["steps"]
    for l in LANGS:
        if f"title_{l}" in tr:
            titles[l] = tr[f"title_{l}"]; steps[l] = tr[f"steps_{l}"]
    diets = set(r.get("diets", []))
    has_img = os.path.exists(os.path.join(OUT, "img", r["id"] + ".webp"))
    return {
        "id": r["id"], "title": r["title"], "titles": titles, "description": r.get("description", ""), "servings": r["servings"],
        "ingredients": res["ingredients"], "steps": r["steps"], "stepsByLang": steps, "prepMin": r.get("prepMin"), "cookMin": r.get("cookMin"),
        "cuisine": r.get("cuisine"), "mealTypes": r.get("mealTypes", []), "diets": sorted(diets), "tags": r.get("tags", []),
        "imageRef": ("img/" + r["id"] + ".webp") if has_img else None, "pack": pack,
        "perServing": serving_nutrition(res),
        "allergens": res["allergens"], "allergensKnown": True,
    }


def serving_nutrition(res):
    """Our engine's per-serving nutrients, unless they disagree strongly (>35% kcal) with the source's published macros:
    then the source's kcal/protein/carbs/fat are used and everything else is marked incomplete (missing != zero)."""
    src = res["r"].get("source_macros")
    if src and res["deviation"] is not None and res["deviation"] > 0.35:
        vals = {"kcal": float(src["kcal"]), "protein": float(src["protein"]), "carbs": float(src["carbs"]), "fat": float(src["fat"])}
        return {"values": vals, "incomplete": sorted(k for k in res["perServing"] if k not in vals)}
    return {"values": res["perServing"], "incomplete": ["kcal", "protein", "carbs", "fat"] if res["unresolved"] else []}


def main():
    ap = argparse.ArgumentParser(); ap.add_argument("--limit", type=int, default=10**9); ap.add_argument("--no-ai", action="store_true")
    a = ap.parse_args()
    foods = Foods()
    recipes = (load_focus() + load_originals())[:a.limit]
    print(f"{len(recipes)} recipes")
    results = []
    with cf.ThreadPoolExecutor(6) as ex:
        futs = {ex.submit(process, foods, r, a.no_ai): r for r in recipes}
        for f in cf.as_completed(futs):
            try:
                res = f.result()
                if res: results.append(res)
            except ai_budget.BudgetExceeded as e:
                print("STOP:", e); ex.shutdown(cancel_futures=True); break
            except Exception as e:
                print("failed", futs[f]["id"], str(e)[:160])
    with cf.ThreadPoolExecutor(8) as ex:
        list(ex.map(lambda res: fetch_image(res["r"]["image"], res["r"]["id"]) if res["r"].get("image") else False, results))
    os.makedirs(OUT, exist_ok=True)
    packs = {k: [] for k in list(PACKS) + ["world"]}
    flagged = []
    for res in results:
        cuisine = res["r"].get("cuisine") or "international"
        if res["deviation"] is not None and res["deviation"] > 0.35:
            flagged.append((res["r"]["id"], round(res["deviation"], 2), res["perServing"].get("kcal"), res["r"]["source_macros"]["kcal"]))
        for k, (_, cuisines) in PACKS.items():
            if cuisine in cuisines:
                packs[k].append(to_recipe(res, k))
        packs["world"].append(to_recipe(res, "world"))
    credits = ["Focus Recipes v1.0 (2026), Focus — focusathletics.app/en/recipes/dataset — CC BY 4.0 (adapted: nutrition recalculated, translated, photos resized)"]
    index = {"version": 1, "packs": []}
    for k, items in packs.items():
        if not items:
            continue
        os.makedirs(os.path.join(OUT, k), exist_ok=True)
        body = json.dumps({"id": k, "version": 1, "credits": credits, "recipes": items}, ensure_ascii=False, separators=(",", ":"))
        open(os.path.join(OUT, k, "pack.json"), "w", encoding="utf-8").write(body)
        img_kb = sum(os.path.getsize(os.path.join(OUT, "img", x["id"] + ".webp")) for x in items if x["imageRef"]) // 1024
        title = PACKS[k][0] if k in PACKS else "World (all)"
        index["packs"].append({"id": k, "title": title, "titles": PACK_TITLES.get(k, {}), "recipes": len(items), "sizeKb": len(body.encode()) // 1024, "imagesKb": img_kb, "version": 1, "credits": credits})
    index["packs"].sort(key=lambda p: (p["id"] == "world", -p["recipes"]))
    json.dump(index, open(os.path.join(OUT, "index.json"), "w", encoding="utf-8"), ensure_ascii=False)
    print("packs:", {p["id"]: p["recipes"] for p in index["packs"]})
    print(f"nutrition deviates >35% from source on {len(flagged)} recipes (source macros used; listed for review):", flagged[:10])
    print(f"spent today {ai_budget.spent_today():.2f} USD")


if __name__ == "__main__":
    main()
