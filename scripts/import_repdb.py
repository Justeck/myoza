"""Builds Myoza's exercise-catalogue assets from the licensed RepDB free tier.

The RepDB dataset is licensed for in-app use only (no redistribution as a dataset), so neither the
source nor anything generated from it is committed to git:

    source        ~/.myoza/datasets/repdb/            (free.json + images/, premium-samples excluded)
    translations  ~/.myoza/datasets/repdb-i18n/       (scripts/translate_repdb.py, AI text only)
    output        ~/.myoza/generated/repdb-assets/    (added as an assets dir by app/build.gradle.kts)
                  ~/.myoza/generated/repdb-wear/      (catalogue only, for the watch)

    python -I scripts/import_repdb.py

Public/CI builds without the dataset still compile; the app then shows only the curated exercises.
Required attribution ("Exercise data by RepDB (repdb.co)") is shown in Settings › About › Credits.
"""
import json, os, re, shutil, sys

HOME = os.path.expanduser("~/.myoza")
SRC = os.path.join(HOME, "datasets", "repdb")
I18N = os.path.join(HOME, "datasets", "repdb-i18n")
OUT = os.path.join(HOME, "generated", "repdb-assets", "repdb")
OUT_WEAR = os.path.join(HOME, "generated", "repdb-wear", "repdb")
LANGS = ["en", "it", "fr", "es", "de", "pt", "ru", "zh", "ar"]

# Curated Myoza exercises (stable ids used by programmes and history) -> RepDB exercise showing the same movement.
# None = no faithful RepDB illustration; the curated procedural demo is kept (never show a misleading image).
CURATED_TO_REPDB = {
    "incline_chest_press_machine": None, "chest_press_machine": "chest-press-machine", "pec_deck": "pec-deck",
    "cable_fly": "cable-fly", "incline_dumbbell_press": "incline-db-press", "dumbbell_bench_press": "db-bench-press",
    "smith_incline_press": "smith-machine-incline-bench-press", "lat_pulldown": "lat-pulldown", "machine_pulldown": None,
    "assisted_pull_up": "assisted-pull-ups", "single_arm_cable_pulldown": "one-arm-lat-pulldown",
    "seated_cable_row": "seated-cable-row", "seated_row_machine": None, "chest_supported_row_machine": "chest-supported-machine-row",
    "lateral_raise_machine": "plate-loaded-lateral-raise", "cable_lateral_raise": "cable-lateral-raise",
    "dumbbell_lateral_raise": "lateral-raise", "shoulder_press_machine": "machine-shoulder-press",
    "dumbbell_shoulder_press": "dumbbell-shoulder-press", "reverse_pec_deck": "machine-reverse-fly", "face_pull": "face-pull",
    "cable_rear_delt_fly": "cable-reverse-fly", "preacher_curl_machine": "machine-preacher-curl", "cable_curl": "cable-curl",
    "dumbbell_curl": "bicep-curl", "cable_triceps_pushdown": "tricep-pushdown",
    "overhead_cable_triceps_extension": "cable-overhead-tricep-extension", "triceps_extension_machine": "machine-triceps-extension",
    "leg_press": "leg-press", "leg_press_selectorized": "horizontal-leg-press", "hack_squat": "hack-squat",
    "leg_extension": "leg-extension", "seated_leg_curl": "seated-leg-curl", "lying_leg_curl": "leg-curl",
    "hip_thrust_machine": "plate-loaded-glute-drive", "glute_kickback_machine": None, "calf_raise_machine": "machine-calf-raise",
    "seated_calf_raise": "seated-calf-raise", "leg_press_calf_raise": None, "ab_crunch_machine": "machine-seated-crunch",
    "cable_crunch": "cable-crunch", "reverse_crunch": "reverse-crunches", "hanging_knee_raise": "hanging-knee-raise",
    "captains_chair_knee_raise": "captains-chair-knee-raise", "upright_bike": "stationary-bike", "sauna": None,
}

MUSCLE = {
    "latissimus_dorsi": "LATS", "trapezius": "UPPER_BACK", "rhomboids": "UPPER_BACK", "infraspinatus_teres_minor": "UPPER_BACK",
    "erector_spinae": "LOWER_BACK", "quadratus_lumborum": "LOWER_BACK", "anterior_deltoid": "FRONT_DELTS",
    "lateral_deltoid": "SIDE_DELTS", "supraspinatus": "SIDE_DELTS", "posterior_deltoid": "REAR_DELTS",
    "biceps_brachii": "BICEPS", "brachialis": "BICEPS", "brachioradialis": "FOREARMS", "forearms": "FOREARMS",
    "forearm_extensors": "FOREARMS", "forearm_flexors": "FOREARMS", "triceps_brachii": "TRICEPS", "pectoralis_major": "CHEST",
    "serratus_anterior": "CHEST", "rectus_abdominis": "ABS", "transverse_abdominis": "ABS", "hip_flexors": "ABS",
    "obliques": "OBLIQUES", "quadriceps": "QUADS", "hamstrings": "HAMSTRINGS", "gluteus_maximus": "GLUTES",
    "gluteus_medius": "GLUTES", "abductors": "GLUTES", "adductors": "ADDUCTORS", "gastrocnemius": "CALVES",
    "soleus": "CALVES", "tibialis_anterior": "CALVES",
}

PLATE = {"leg_press", "hack_squat", "smith_machine", "sled", "plates"}
CARDIO_EQ = {"treadmill", "bicycle", "stationary_bike", "air_bike", "elliptical", "rower", "jump_rope", "battle_rope", "climbing_rope"}
BODY_EQ = {None, "pull_up_bar", "rings", "dip_station", "suspension_trainer", "flat_bench", "plyo_box", "bosu_ball",
           "stability_ball", "ab_wheel", "glute_ham_developer"}


def equipment(e):
    q = e.get("equipment")
    if q in CARDIO_EQ: return "CARDIO_MACHINE"
    if q == "cable": return "CABLE"
    if q == "dumbbell": return "DUMBBELL"
    if q == "kettlebell": return "KETTLEBELL"
    if q in ("barbell", "ez_bar", "trap_bar"): return "BARBELL"
    if q in ("resistance_band", "loop_band"): return "BAND"
    if q in PLATE or (q or "").startswith("plate_loaded"): return "PLATE_LOADED_MACHINE"
    if q and (q.endswith("_machine") or q in ("leg_curl", "leg_extension", "pec_deck")): return "SELECTORIZED_MACHINE"
    if q in BODY_EQ: return "BODYWEIGHT"
    return "OTHER"


def pattern(e):
    i, cat, force = e["id"], e.get("category"), e.get("force_type")
    prim = e.get("primary_muscles") or []
    has = lambda *ws: any(w in i for w in ws)
    if cat == "stretching": return "MOBILITY"
    if cat == "cardio": return "CONDITIONING"
    if cat in ("olympic", "plyometrics"): return "POWER"
    if has("carry", "farmer", "walk"): return "CARRY"
    if has("plank", "hold", "hollow", "dead-bug", "bird-dog", "wall-sit") and not has("row", "press", "curl"): return "ISOMETRIC"
    if has("fly", "pec-deck", "crossover") and "posterior_deltoid" not in prim: return "CHEST_FLY"
    if "posterior_deltoid" in prim or has("reverse-fly", "rear-delt", "face-pull"): return "REAR_DELT_FLY"
    if "lateral_deltoid" in prim or has("lateral-raise", "upright-row"): return "SHOULDER_ABDUCTION"
    if has("pulldown", "pull-up", "pull-ups", "chin-up", "chin-ups", "pullover"): return "VERTICAL_PULL"
    if has("row"): return "HORIZONTAL_PULL"
    if has("curl") and not has("leg-curl", "nordic", "ball-leg"): return "ELBOW_FLEXION"
    if "triceps_brachii" in prim[:1] or has("pushdown", "skull", "tricep", "kickback") and "triceps_brachii" in prim: return "ELBOW_EXTENSION"
    if has("leg-curl", "nordic", "ball-leg-curl", "hamstring-curl"): return "KNEE_FLEXION"
    if has("leg-extension"): return "KNEE_EXTENSION"
    if "gastrocnemius" in prim or "soleus" in prim or has("calf"): return "PLANTAR_FLEXION"
    if has("deadlift", "rdl", "good-morning", "hinge", "swing", "back-extension", "hyperextension"): return "HIP_HINGE"
    if has("hip-thrust", "glute-bridge", "glute-drive", "kickback", "abduction", "clamshell", "fire-hydrant"): return "HIP_EXTENSION"
    if has("squat", "lunge", "leg-press", "step-up", "split", "pistol", "sled-push", "thruster") or prim[:1] == ["quadriceps"]: return "SQUAT"
    if prim[:1] == ["gluteus_maximus"]: return "HIP_EXTENSION"
    if has("knee-raise", "leg-raise", "toes-to-bar", "reverse-crunch", "v-up", "mountain"): return "HIP_FLEXION"
    if any(m in prim for m in ("rectus_abdominis", "obliques", "transverse_abdominis")) or has("crunch", "sit-up", "twist"): return "SPINAL_FLEXION"
    if has("incline") and force == "push": return "INCLINE_PUSH"
    if "pectoralis_major" in prim or has("push-up", "bench", "chest-press", "dip"): return "HORIZONTAL_PUSH"
    if "anterior_deltoid" in prim or has("overhead-press", "shoulder-press", "military", "push-press"): return "VERTICAL_PUSH"
    if force == "pull": return "HORIZONTAL_PULL"
    return "OTHER"


def detectability(pat, eq):
    if pat in ("MOBILITY", "ISOMETRIC", "CARRY", "CONDITIONING"): return "NONE"
    if pat in ("SQUAT", "KNEE_FLEXION", "KNEE_EXTENSION", "PLANTAR_FLEXION", "HIP_EXTENSION", "HIP_FLEXION"):
        return "MEDIUM" if eq in ("DUMBBELL", "KETTLEBELL", "BARBELL") and pat == "SQUAT" else "LOW"
    if pat in ("SPINAL_FLEXION", "HIP_HINGE", "POWER", "OTHER"): return "MEDIUM"
    return "HIGH"


def load_type(e, pat):
    if pat in ("MOBILITY", "ISOMETRIC", "CONDITIONING") or re.search(r"(hold|plank|stretch|walk)", e["id"]): return "DURATION"
    if "assisted" in e["id"]: return "ASSISTED"
    if e.get("is_bodyweight"): return "BODYWEIGHT"
    return "EXTERNAL_WEIGHT"


def increment(eq):
    return {"DUMBBELL": 2.0, "KETTLEBELL": 4.0, "BARBELL": 2.5, "PLATE_LOADED_MACHINE": 5.0, "CABLE": 2.5,
            "SELECTORIZED_MACHINE": 2.5, "BAND": 0.0, "BODYWEIGHT": 0.0, "CARDIO_MACHINE": 0.0}.get(eq, 2.5)


def main():
    if not os.path.exists(os.path.join(SRC, "free.json")):
        sys.exit(f"RepDB not found in {SRC}")
    data = json.load(open(os.path.join(SRC, "free.json"), encoding="utf-8"))
    ex = data["exercises"]
    by_id = {e["id"]: e for e in ex}
    repdb_to_curated = {v: k for k, v in CURATED_TO_REPDB.items() if v}
    missing = [v for v in repdb_to_curated if v not in by_id]
    if missing: sys.exit(f"Mapping points to unknown RepDB ids: {missing}")

    for d in (OUT, OUT_WEAR):
        shutil.rmtree(d, ignore_errors=True)
        os.makedirs(d)
    img_out = os.path.join(OUT, "img")
    os.makedirs(img_out)

    catalog, frames_of = [], {}
    for e in ex:
        frames = e["images"]["flat"]
        frames_of[e["id"]] = frames
        for f in frames:
            shutil.copyfile(os.path.join(SRC, "images", "flat", f"{e['id']}-{f}.webp"), os.path.join(img_out, f"{e['id']}-{f}.webp"))
        if e["id"] in repdb_to_curated:
            continue  # shown through its curated twin (keeps history ids stable)
        eq = equipment(e)
        pat = pattern(e)
        prim = [MUSCLE[m] for m in e.get("primary_muscles") or [] if m in MUSCLE]
        sec = [MUSCLE[m] for m in e.get("secondary_muscles") or [] if m in MUSCLE and MUSCLE[m] not in prim]
        if not prim:
            prim = ["CARDIO"] if pat == "CONDITIONING" else (sec[:1] or ["CARDIO"])
        alts = [a for a in (e.get("equipment_alternatives") or [])]
        catalog.append({
            "id": e["id"], "equipment": eq, "pattern": pat,
            "primary": list(dict.fromkeys(prim)), "secondary": list(dict.fromkeys(sec)),
            "loadType": load_type(e, pat), "repDetectability": detectability(pat, eq),
            "defaultIncrementKg": increment(eq), "unilateral": bool(e.get("is_unilateral")),
            "alternatives": [repdb_to_curated.get(a, a) for a in alts if a in by_id],
            "mediaId": e["id"], "mediaFrames": len(frames), "source": "REPDB",
            "category": e.get("category"), "difficulty": e.get("difficulty"), "variationGroup": e.get("variation_group"),
            "equipmentKey": e.get("equipment"), "bodyPart": e.get("body_part"),
            "muscles": e.get("primary_muscles") or [], "secondaryMuscles": e.get("secondary_muscles") or [],
            "tags": (e.get("tags") or []) + (e.get("goals") or []), "met": e.get("met"),
            "requires": e.get("additional_required_equipment") or [],
        })
    curated_media = {k: {"mediaId": v, "mediaFrames": len(frames_of[v]), "met": by_id[v].get("met"),
                         "variationGroup": by_id[v].get("variation_group"), "difficulty": by_id[v].get("difficulty"),
                         "muscles": by_id[v].get("primary_muscles") or [], "secondaryMuscles": by_id[v].get("secondary_muscles") or [],
                         "category": by_id[v].get("category"), "equipmentKey": by_id[v].get("equipment")}
                     for k, v in CURATED_TO_REPDB.items() if v}
    cat = {"version": data.get("generated_at"), "exercises": catalog, "curated": curated_media,
           "aliases": repdb_to_curated}
    for d in (OUT, OUT_WEAR):
        json.dump(cat, open(os.path.join(d, "catalog.json"), "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))

    # dictionaries (muscles/equipment) with names in the source languages + translations if present
    i18n = {lang: (json.load(open(os.path.join(I18N, f"{lang}.json"), encoding="utf-8")) if os.path.exists(os.path.join(I18N, f"{lang}.json")) else {}) for lang in LANGS}
    os.makedirs(os.path.join(OUT, "text"))
    stats = {}
    for lang in LANGS:
        out, tr = {}, i18n[lang]
        for e in ex:
            t = tr.get(e["id"], {})
            def pick(field, fallback_en=True):
                v = e.get(f"{field}_{lang}") if lang in ("en", "de", "es") else None
                v = v or t.get(field)
                return v
            name = pick("name")
            if not name:
                continue  # no translation yet: ExerciseTexts falls back to English
            target = repdb_to_curated.get(e["id"], e["id"])
            out[target if target == e["id"] else e["id"]] = {
                "name": name, "tutorial": pick("description") or "", "execution": pick("instructions") or [],
                "cues": pick("tips") or [], "commonMistake": t.get("mistake") or i18n["en"].get(e["id"], {}).get("mistake", "") if lang == "en" else t.get("mistake", ""),
                "aliases": (e.get("synonyms") or []) if lang == "en" else t.get("aliases", []),
            }
        stats[lang] = len(out)
        json.dump(out, open(os.path.join(OUT, "text", f"{lang}.json"), "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    dicts = {"muscles": {k: {"en": v.get("name_en"), "de": v.get("name_de"), "es": v.get("name_es"), "region": v.get("region"),
                             **{l: i18n[l].get("_muscles", {}).get(k) for l in LANGS if l not in ("en", "de", "es")}} for k, v in data["muscles"].items()},
             "equipment": {k: {"en": v.get("name_en"), "de": v.get("name_de"), "es": v.get("name_es"),
                               **{l: i18n[l].get("_equipment", {}).get(k) for l in LANGS if l not in ("en", "de", "es")}} for k, v in data["equipment"].items()}}
    json.dump(dicts, open(os.path.join(OUT, "dictionaries.json"), "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    size = sum(os.path.getsize(os.path.join(dp, f)) for dp, _, fs in os.walk(OUT) for f in fs)
    print(f"catalogue: {len(catalog)} RepDB exercises (+{len(curated_media)} curated twins), images {len(os.listdir(img_out))}, "
          f"texts per language {stats}, total {size / 1e6:.1f} MB")


if __name__ == "__main__":
    main()
