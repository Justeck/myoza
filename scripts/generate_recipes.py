"""Writes original Myoza recipes to fill the gaps the licensed collections leave (cuisines, meal types, diets, budgets).

Only titles/ingredients/steps are written by AI; nutrition is always calculated afterwards from the food database by
scripts/build_recipes.py. Output: ~/.myoza/datasets/recipes/originals/<cuisine>.json (resumable, outside git).
Owner review: originals are listed in the console/docs before a public release.

    python -I scripts/generate_recipes.py [max_recipes]
"""
import concurrent.futures as cf, json, os, sys, threading
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ai_budget  # noqa: E402

HOME = os.path.expanduser("~/.myoza")
OUT = os.path.join(HOME, "datasets", "recipes", "originals")
FOCUS = os.path.join(HOME, "datasets", "recipes", "focus", "focus-recipes.json")
MODEL = os.environ.get("MYOZA_RECIPE_WRITER", "gpt-6.2-sol")
lock = threading.Lock()

# cuisine -> how many originals to aim for (Focus already covers the Americas well)
CUISINES = {
    "italian": 260, "french": 110, "spanish": 80, "greek": 70, "portuguese": 50, "german": 60, "british": 60, "irish": 25, "nordic": 40,
    "polish": 35, "hungarian": 20, "russian": 35, "turkish": 60, "lebanese": 50, "middle_eastern": 40, "moroccan": 45, "north_african": 25,
    "west_african": 40, "east_african": 30, "south_african": 20, "indian": 120, "pakistani": 25, "chinese": 110, "japanese": 90, "korean": 60,
    "thai": 60, "vietnamese": 50, "indonesian": 35, "filipino": 30, "malaysian": 25, "american": 60, "mexican": 40, "brazilian": 25, "caribbean": 30,
    "international": 120,
}
MEAL_MIX = [("BREAKFAST", 0.18), ("LUNCH", 0.27), ("DINNER", 0.30), ("SNACK", 0.13), ("DESSERT", 0.12)]
STYLES = ["classic home cooking", "high-protein (≥30 g per serving for mains)", "vegetarian", "vegan", "quick (≤20 min total)",
          "budget-friendly", "light (lower calorie, satisfying)", "family meal / batch cooking", "gluten-free", "pre/post-workout friendly"]
BATCH = 6

SCHEMA = {"type": "object", "additionalProperties": False, "required": ["recipes"], "properties": {"recipes": {"type": "array", "items": {
    "type": "object", "additionalProperties": False,
    "required": ["title", "description", "servings", "prepMin", "cookMin", "ingredients", "steps", "mealTypes", "diets", "tags", "costTier", "equipment", "difficulty"],
    "properties": {
        "title": {"type": "string"}, "description": {"type": "string"}, "servings": {"type": "integer"},
        "prepMin": {"type": "integer"}, "cookMin": {"type": "integer"},
        "ingredients": {"type": "array", "items": {"type": "string"}}, "steps": {"type": "array", "items": {"type": "string"}},
        "mealTypes": {"type": "array", "items": {"type": "string", "enum": ["BREAKFAST", "LUNCH", "DINNER", "SNACK", "DESSERT"]}},
        "diets": {"type": "array", "items": {"type": "string", "enum": ["vegetarian", "vegan", "pescatarian", "gluten_free", "lactose_free", "egg_free", "nut_free", "halal"]}},
        "tags": {"type": "array", "items": {"type": "string", "enum": ["high_protein", "quick", "meal_prep", "low_calorie", "budget", "family", "no_cook", "one_pot", "kid_friendly", "post_workout"]}},
        "costTier": {"type": "integer"}, "equipment": {"type": "array", "items": {"type": "string", "enum": ["stove", "oven", "microwave", "blender", "air_fryer", "grill", "none"]}},
        "difficulty": {"type": "integer"},
    }}}}}

SYSTEM = ("You are a professional recipe developer writing ORIGINAL recipes for the Myoza app (training + nutrition). Write real, "
          "authentic, delicious everyday dishes people actually cook — not bodybuilder clichés. Each recipe must be your own wording "
          "(never copy a published recipe). Ingredients: one per line formatted 'Ingredient name: quantity with metric weight', e.g. "
          "'Spaghetti, dry: 320 g', 'Olive oil: 2 tbsp (27 g)', 'Egg: 2 large (100 g)'; give grams for everything except water/salt/pepper to "
          "taste. Steps: clear imperative steps. Servings 1-6. Respect the requested style (vegetarian/vegan/gluten-free must truly be so). "
          "diets lists only diets the recipe really satisfies. costTier 1 cheap · 2 medium · 3 premium. difficulty 1-3. Do not repeat any of "
          "the titles listed as already existing; vary proteins, vegetables and techniques across the batch.")


def existing_titles():
    titles = {}
    if os.path.exists(FOCUS):
        for r in json.load(open(FOCUS, encoding="utf-8"))["recipes"]:
            titles.setdefault(r["cuisine"], []).append(r["title_en"])
    if os.path.isdir(OUT):
        for f in os.listdir(OUT):
            if f.endswith(".json"):
                for r in json.load(open(os.path.join(OUT, f), encoding="utf-8")):
                    titles.setdefault(r["cuisine"], []).append(r["title"])
    return titles


def write(cuisine, meal, style, avoid):
    user = json.dumps({"cuisine": cuisine.replace("_", " "), "meal_type": meal, "style": style, "how_many": BATCH, "already_existing_titles": avoid[-80:]}, ensure_ascii=False)
    out, usd = ai_budget.call(MODEL, SYSTEM, user, SCHEMA, "recipes", purpose="recipe-write", reserve_usd=0.06, effort="low")
    return out["recipes"], usd


def main():
    cap = int(sys.argv[1]) if len(sys.argv) > 1 else 10**9
    os.makedirs(OUT, exist_ok=True)
    titles = existing_titles()
    jobs = []
    for cuisine, target in CUISINES.items():
        have = len([t for t in titles.get(cuisine, [])]) if os.path.exists(os.path.join(OUT, cuisine + ".json")) else 0
        need = max(0, target - have)
        for meal, share in MEAL_MIX:
            n = round(need * share / BATCH)
            for k in range(n):
                jobs.append((cuisine, meal, STYLES[(k + len(jobs)) % len(STYLES)]))
    jobs = jobs[: max(1, cap // BATCH)]
    print(f"{len(jobs)} batches (~{len(jobs) * BATCH} recipes)")
    made = 0
    with cf.ThreadPoolExecutor(5) as ex:
        futs = {ex.submit(write, c, m, s, titles.get(c, [])): (c, m, s) for c, m, s in jobs}
        for f in cf.as_completed(futs):
            c, m, s = futs[f]
            try:
                recs, _ = f.result()
            except ai_budget.BudgetExceeded as e:
                print("STOP:", e); ex.shutdown(cancel_futures=True); break
            except Exception as e:
                print("batch failed:", str(e)[:120]); continue
            with lock:
                p = os.path.join(OUT, c + ".json")
                cur = json.load(open(p, encoding="utf-8")) if os.path.exists(p) else []
                known = {x["title"].lower() for x in cur} | {t.lower() for t in titles.get(c, [])}
                for r in recs:
                    if r["title"].lower() in known or len(r["ingredients"]) < 2:
                        continue
                    slug = "".join(ch if ch.isalnum() else "-" for ch in r["title"].lower()).strip("-")[:60]
                    cur.append({**r, "id": f"myoza-{c}-{slug}", "source": "myoza", "cuisine": c, "image": None})
                    known.add(r["title"].lower()); titles.setdefault(c, []).append(r["title"]); made += 1
                json.dump(cur, open(p, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
    print(f"wrote {made} recipes; spent today {ai_budget.spent_today():.2f} USD")


if __name__ == "__main__":
    main()
