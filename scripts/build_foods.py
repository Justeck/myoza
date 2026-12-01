"""Builds Myoza's bundled generic-food database (SQLite) from open food-composition tables.

Sources (downloaded to ~/.myoza/datasets/foods/, never committed):
  usda/   USDA FoodData Central — Foundation Foods, SR Legacy, FNDDS survey foods (public domain, CC0)
  names/  optional AI-generated multilingual common names (scripts/name_foods.py), {lang}.json  id -> name

Output: ~/.myoza/generated/food-assets/foods/foods.db (added to the app's assets by app/build.gradle.kts).

    python -I scripts/build_foods.py

Rules kept by the builder:
  * per-100 g values; a nutrient that is not reported is ABSENT (never written as 0)
  * provenance per food (source + quality + source id), household portions kept as servings
  * baby foods and pet-like/industrial entries are dropped; names are kept verbatim in English
"""
import csv, glob, json, os, re, sqlite3, sys, unicodedata

HOME = os.path.expanduser("~/.myoza")
SRC = os.path.join(HOME, "datasets", "foods")
OUT_DIR = os.path.join(HOME, "generated", "food-assets", "foods")
LANGS = ["en", "it", "fr", "es", "de", "pt", "ru", "zh", "ar"]

# FoodData Central nutrient ids -> Myoza keys (energy: kcal 1008, Atwater general 2047, specific 2048)
NUTR = {
    "1008": "kcal", "2047": "kcal_atwater", "2048": "kcal_atwater2", "1003": "protein", "1004": "fat", "1005": "carbs",
    "1050": "carbs_sum", "1079": "fiber", "2000": "sugar", "1063": "sugar", "1258": "satFat", "1093": "sodium",
    "1092": "potassium", "1087": "calcium", "1089": "iron", "1090": "magnesium", "1095": "zinc", "1162": "vitC",
    "1114": "vitD", "1178": "vitB12", "1106": "vitA", "1190": "folate", "1177": "folate_total", "1018": "alcohol",
    "1057": "caffeine", "1051": "water", "1404": "n3_ala", "1278": "n3_epa", "1272": "n3_dha",
    # FNDDS (survey) files use the legacy SR nutrient numbers
    "208": "kcal", "203": "protein", "204": "fat", "205": "carbs", "291": "fiber", "269": "sugar", "606": "satFat",
    "307": "sodium", "306": "potassium", "301": "calcium", "303": "iron", "304": "magnesium", "309": "zinc", "401": "vitC",
    "328": "vitD", "418": "vitB12", "320": "vitA", "435": "folate", "417": "folate_total", "221": "alcohol", "262": "caffeine",
    "255": "water", "851": "n3_ala", "629": "n3_epa", "621": "n3_dha",
}
GROUP = [  # (regex on category/description, group)
    (r"baby food", None), (r"dairy|milk|cheese|yogurt|cream", "dairy"), (r"\begg", "egg"), (r"spice|herb", "spice"),
    (r"fats and oils|oil|butter|margarine", "oil"), (r"poultry|chicken|turkey", "meat"), (r"soup|sauce|gravy", "sauce"),
    (r"sausage|luncheon|pork|beef|lamb|veal|game|meat", "meat"), (r"breakfast cereal|cereal grain|pasta|rice|bread|baked|grain", "grain"),
    (r"fruit", "fruit"), (r"vegetable|potato", "vegetable"), (r"nut|seed", "nut"), (r"legume|bean|lentil|tofu|soy", "legume"),
    (r"fish|shellfish|seafood|tuna|salmon", "fish"), (r"beverage|drink|juice|coffee|tea|water|soda|alcohol|beer|wine", "drink"),
    (r"sweet|candy|sugar|dessert|chocolate|snack", "sweet"), (r"fast food|restaurant|meal|entree|pizza|sandwich|burger|mixed dish", "dish"),
]
UNIT_NAMES = {"cup": "cup", "tablespoon": "tbsp", "teaspoon": "tsp", "fl oz": "fl_oz", "oz": "oz", "slice": "slice", "piece": "piece",
              "serving": "serving", "package": "package", "container": "container", "bottle": "bottle", "can": "can"}


def fold(s):
    return "".join(c for c in unicodedata.normalize("NFD", s.lower()) if unicodedata.category(c) != "Mn")


def read(path):
    with open(path, encoding="utf-8", newline="") as f:
        yield from csv.DictReader(f)


def group_of(cat, desc):
    t = (cat + " " + desc).lower()
    for rx, g in GROUP:
        if re.search(rx, t):
            return g if g else "DROP"
    return "other"


def load_release(folder, kind, quality):
    folder = glob.glob(os.path.join(SRC, "usda", folder + "*", "*"))[0]
    cats = {}
    for name in ("food_category.csv", "wweia_food_category.csv"):
        p = os.path.join(folder, name)
        if os.path.exists(p):
            for r in read(p):
                cats[r.get("id") or r.get("wweia_food_category")] = r.get("description") or r.get("wweia_food_category_description", "")
    units = {r["id"]: r["name"] for r in read(os.path.join(folder, "measure_unit.csv"))} if os.path.exists(os.path.join(folder, "measure_unit.csv")) else {}
    foods = {}
    for r in read(os.path.join(folder, "food.csv")):
        if r["data_type"] != kind:
            continue
        foods[r["fdc_id"]] = {"id": f"usda:{r['fdc_id']}", "name": r["description"].strip(), "cat": cats.get(r.get("food_category_id", ""), ""),
                              "n": {}, "servings": [], "quality": quality, "src": "USDA", "kind": kind}
    for r in read(os.path.join(folder, "food_nutrient.csv")):
        f = foods.get(r["fdc_id"])
        k = NUTR.get(r["nutrient_id"])
        if not f or not k or r["amount"] in ("", None):
            continue
        f["n"].setdefault(k, float(r["amount"]))
    p = os.path.join(folder, "food_portion.csv")
    if os.path.exists(p):
        for r in read(p):
            f = foods.get(r["fdc_id"])
            if not f or not r["gram_weight"]:
                continue
            g = float(r["gram_weight"])
            if g <= 0:
                continue
            amt = float(r["amount"] or 1) or 1
            unit = units.get(r["measure_unit_id"], "")
            label = (r.get("portion_description") or "").strip() or " ".join(x for x in [r["amount"] if amt != 1 else "", unit if unit != "undetermined" else "", r.get("modifier") or ""] if x).strip()
            if not label:
                continue
            f["servings"].append({"label": label[:60], "grams": round(g / amt if unit in UNIT_NAMES else g, 2), "unit": UNIT_NAMES.get(unit)})
    return foods


COFID_COLS = {"1.3 Proximates": {"WATER": "water", "PROT": "protein", "FAT": "fat", "CHO": "carbs", "KCALS": "kcal", "TOTSUG": "sugar",
                                    "ALCO": "alcohol", "AOACFIB": "fiber", "ENGFIB": "fiber_nsp", "SATFOD": "satFat", "TOTn3PFOD": "omega3"},
              "1.4 Inorganics": {"NA": "sodium", "K": "potassium", "CA": "calcium", "MG": "magnesium", "FE": "iron", "ZN": "zinc"},
              "1.5 Vitamins": {"RETEQU": "vitA", "VITD": "vitD", "VITB12": "vitB12", "FOLT": "folate_total", "VITC": "vitC"}}
COFID_GROUP = {"A": "grain", "B": "dairy", "C": "egg", "D": "vegetable", "F": "fruit", "G": "nut", "H": "spice", "J": "fish", "M": "meat",
               "O": "oil", "P": "drink", "Q": "drink", "S": "sweet", "W": "sauce"}


def cofid_value(v):
    if v is None: return None
    t = str(v).strip()
    if t in ("", "N"): return None          # not determined: unknown, never zero
    if t.lower() == "tr": return 0.0        # trace
    try: return float(t.replace("(", "").replace(")", ""))
    except ValueError: return None


def load_cofid():
    path = os.path.join(SRC, "cofid", "CoFID_2021.xlsx")
    if not os.path.exists(path):
        return {}
    import openpyxl
    wb = openpyxl.load_workbook(path, read_only=True)
    foods = {}
    for sheet, cols in COFID_COLS.items():
        rows = wb[sheet].iter_rows(values_only=True)
        next(rows); codes = next(rows); next(rows)
        idx = {c: i for i, c in enumerate(codes) if c in cols}
        for r in rows:
            if not r or not r[0]:
                continue
            f = foods.setdefault(r[0], {"id": f"cofid:{r[0]}", "name": str(r[1]).strip(), "cat": str(r[3] or ""), "n": {}, "servings": [],
                                        "quality": "ANALYSED", "src": "COFID", "kind": "cofid"})
            for code, i in idx.items():
                v = cofid_value(r[i])
                if v is not None:
                    f["n"].setdefault(cols[code], v)
    for f in foods.values():
        if "fiber" not in f["n"] and "fiber_nsp" in f["n"]:
            f["n"]["fiber"] = f["n"]["fiber_nsp"]
    return foods


def finalize(f):
    n = f["n"]
    if "kcal" not in n:
        for alt in ("kcal_atwater2", "kcal_atwater"):
            if alt in n:
                n["kcal"] = n[alt]; break
    if "carbs" not in n and "carbs_sum" in n:
        n["carbs"] = n["carbs_sum"]
    if "folate" not in n and "folate_total" in n:
        n["folate"] = n["folate_total"]
    n3 = [n[k] for k in ("n3_ala", "n3_epa", "n3_dha") if k in n]
    if n3:
        n["omega3"] = sum(n3)
    if "sodium" in n:
        n["salt"] = n["sodium"] * 2.5 / 1000
    for k in list(n):
        if k not in ("kcal", "protein", "fat", "carbs", "fiber", "sugar", "satFat", "sodium", "salt", "potassium", "calcium", "iron", "magnesium",
                     "zinc", "vitC", "vitD", "vitB12", "vitA", "folate", "alcohol", "caffeine", "water", "omega3"):
            del n[k]
    return {k: round(v, 3) for k, v in n.items()}


def density(f):
    # g/ml from a cup/tbsp/tsp/fl oz portion when present
    ml = {"cup": 240.0, "tbsp": 14.79, "tsp": 4.93, "fl_oz": 29.57}
    for s in f["servings"]:
        if s.get("unit") in ml:
            return round(s["grams"] / ml[s["unit"]], 3)
    return None


def state(name):
    t = name.lower()
    if re.search(r"\b(raw|uncooked|dry|dried)\b", t): return "RAW"
    if re.search(r"\b(cooked|boiled|roasted|grilled|baked|fried|steamed|braised|broiled|stewed|microwaved)\b", t): return "COOKED"
    return "AS_SOLD"


def main():
    if not os.path.isdir(os.path.join(SRC, "usda")):
        sys.exit("USDA files missing in ~/.myoza/datasets/foods/usda")
    all_foods = {}
    for folder, kind, q in (("FoodData_Central_foundation_food_csv", "foundation_food", "ANALYSED"),
                            ("FoodData_Central_sr_legacy_food_csv", "sr_legacy_food", "ANALYSED"),
                            ("FoodData_Central_survey_food_csv", "survey_fndds_food", "CALCULATED")):
        got = load_release(folder, kind, q)
        print(f"{kind}: {len(got)}")
        all_foods.update(got)
    cofid = load_cofid()
    print(f"cofid: {len(cofid)}")
    all_foods.update({k: v for k, v in cofid.items()})
    names = {}
    for lang in LANGS:
        p = os.path.join(SRC, "names", f"{lang}.json")
        names[lang] = json.load(open(p, encoding="utf-8")) if os.path.exists(p) else {}
    os.makedirs(OUT_DIR, exist_ok=True)
    out = os.path.join(OUT_DIR, "foods.db")
    if os.path.exists(out):
        os.remove(out)
    db = sqlite3.connect(out)
    db.executescript("""
        CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT);
        CREATE TABLE food(id TEXT PRIMARY KEY, name TEXT NOT NULL, grp TEXT, src TEXT, quality TEXT, state TEXT,
                          n TEXT NOT NULL, servings TEXT, density REAL, kcal REAL, protein REAL, rank INTEGER);
        CREATE TABLE food_name(food_id TEXT NOT NULL, lang TEXT NOT NULL, name TEXT NOT NULL, fold TEXT NOT NULL);
        CREATE INDEX food_name_lang ON food_name(lang, fold);
        CREATE INDEX food_name_id ON food_name(food_id);
    """)
    kept = dropped = 0
    for fid, f in all_foods.items():
        g = COFID_GROUP.get(f["cat"][:1], "other") if f["src"] == "COFID" else group_of(f["cat"], f["name"])
        n = finalize(f)
        if g == "DROP" or "kcal" not in n or not {"protein", "fat", "carbs"} & n.keys():
            dropped += 1
            continue
        servings = []
        seen = set()
        for s in f["servings"]:
            key = (s["label"].lower(), s["grams"])
            if key in seen: continue
            seen.add(key); servings.append({"label": s["label"], "grams": s["grams"]})
        # simple everyday items first in search: shorter names, analysed tables, fewer commas
        brand = bool(re.search(r"[A-Z]{3,}|®|(Oscar Mayer|Kraft|Kellogg|Nestle|General Mills|Pillsbury|McDONALD|Campbell)", f["name"]))
        rank = len(f["name"]) + 15 * f["name"].count(",") + (0 if f["quality"] == "ANALYSED" else 20) + (80 if brand else 0)
        db.execute("INSERT INTO food VALUES (?,?,?,?,?,?,?,?,?,?,?,?)", (f["id"], f["name"], g, f["src"], f["quality"], state(f["name"]),
                   json.dumps(n, separators=(",", ":")), json.dumps(servings[:8], separators=(",", ":"), ensure_ascii=False), density(f),
                   n.get("kcal"), n.get("protein"), rank))
        db.execute("INSERT INTO food_name VALUES (?,?,?,?)", (f["id"], "src", f["name"], fold(f["name"])))
        for lang in LANGS:
            nm = names[lang].get(f["id"])
            if nm:
                for one in ([nm] if isinstance(nm, str) else nm):
                    db.execute("INSERT INTO food_name VALUES (?,?,?,?)", (f["id"], lang, one, fold(one)))
        kept += 1
    db.execute("INSERT INTO meta VALUES ('version', '2026.12.1'), ('sources', 'USDA FoodData Central (Foundation 2026-10, SR Legacy 2018-04, FNDDS 2024-10), public domain; UK CoFID 2021 (McCance and Widdowson), Open Government Licence v3.0')")
    db.commit()
    db.execute("VACUUM")
    db.close()
    print(f"kept {kept}, dropped {dropped}, size {os.path.getsize(out) / 1e6:.1f} MB -> {out}")


if __name__ == "__main__":
    main()
