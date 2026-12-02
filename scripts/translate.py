"""Translate Myoza UI strings and exercise content with the OpenAI API.

    python -I scripts/translate.py [--langs it,fr,...] [--only strings|exercises|wear] [--force]

Reads the API key from ~/.myoza/secrets.properties (never printed). Output files are committed;
re-run only for new/changed English strings (existing translations are kept unless --force).
Placeholders (%1$s, %d, …) are validated; failing items fall back to English and are reported.
"""
import json, os, re, sys, time, urllib.request
import xml.etree.ElementTree as ET
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ai_budget  # noqa: E402  shared daily cap + spend ledger
from xml.sax.saxutils import escape

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LANGS = {
    "it": ("Italian", "values-it"), "fr": ("French", "values-fr"), "es": ("Spanish", "values-es"),
    "de": ("German", "values-de"), "pt": ("Portuguese", "values-pt"), "ru": ("Russian", "values-ru"),
    "zh": ("Simplified Chinese", "values-zh-rCN"), "ar": ("Arabic", "values-ar"),
}
PLURAL_QTY = {"it": ["one", "other"], "fr": ["one", "many", "other"], "es": ["one", "many", "other"], "de": ["one", "other"],
              "pt": ["one", "many", "other"], "ru": ["one", "few", "many", "other"], "zh": ["other"], "ar": ["zero", "one", "two", "few", "many", "other"]}
MODEL = os.environ.get("MYOZA_TRANSLATE_MODEL", "gpt-6.2-sol")


def key():
    with open(os.path.expanduser("~/.myoza/secrets.properties"), encoding="utf-8") as f:
        for line in f:
            if line.startswith("OPENAI_API_KEY="):
                return line.split("=", 1)[1].strip()
    raise SystemExit("No OPENAI_API_KEY in ~/.myoza/secrets.properties")


USAGE = {"in": 0, "out": 0}


def ask(system, payload, schema_name="out"):
    body = {
        "model": MODEL, "instructions": system, "input": "Input JSON: " + json.dumps(payload, ensure_ascii=False), "store": False,
        "reasoning": {"effort": "low"},
        "text": {"format": {"type": "json_object"}},
    }
    ai_budget.check(0.05)
    for attempt in range(4):
        try:
            req = urllib.request.Request("https://api.openai.com/v1/responses", data=json.dumps(body).encode(),
                                         headers={"Authorization": "Bearer " + key(), "Content-Type": "application/json"})
            with urllib.request.urlopen(req, timeout=300) as r:
                d = json.load(r)
            USAGE["in"] += d["usage"]["input_tokens"]; USAGE["out"] += d["usage"]["output_tokens"]
            ai_budget.record(MODEL, "ui-translate", d["usage"]["input_tokens"], d["usage"]["output_tokens"])
            text = "".join(c.get("text", "") for o in d["output"] if o.get("type") == "message" for c in o["content"])
            return json.loads(text)
        except Exception as e:  # noqa
            detail = e.read().decode()[:200] if hasattr(e, "read") else ""
            print("  retry", attempt + 1, type(e).__name__, str(e)[:120], detail)
            time.sleep(3 * (attempt + 1))
    raise RuntimeError("translation failed")


PH = re.compile(r"%(\d+\$)?[sd]|%%")


def placeholders(s):
    return sorted(PH.findall(s))


def load_strings(path):
    tree = ET.parse(path)
    strings, plurals = {}, {}
    for el in tree.getroot():
        if el.get("translatable") == "false":
            continue
        if el.tag == "string":
            strings[el.get("name")] = (el.text or "").replace("\\'", "'")
        elif el.tag == "plurals":
            plurals[el.get("name")] = {i.get("quantity"): (i.text or "") for i in el}
    return strings, plurals


def xml_text(s):
    s = escape(s).replace("'", "\\'")
    if s.startswith("@") or s.startswith("?"):
        s = "\\" + s
    return s


def translate_strings(lang, src_dir, force):
    name, folder = LANGS[lang]
    en_path = os.path.join(ROOT, src_dir, "values", "strings.xml")
    out_path = os.path.join(ROOT, src_dir, folder, "strings.xml")
    strings, plurals = load_strings(en_path)
    existing = {}
    if os.path.exists(out_path) and not force:
        existing, _ = load_strings(out_path)
    todo = {k: v for k, v in strings.items() if k not in existing}
    system = (f"You are a professional app localiser for a premium gym/fitness app called Myoza. Translate the JSON values from English into {name}. "
              "Return a JSON object with exactly the same keys. Keep placeholders like %1$s, %2$d, %d exactly. Keep 'Myoza' untranslated. "
              "Use natural, concise UI language as used by modern fitness apps in that language; keep button labels short. "
              "Gym terms: use the terminology people actually use in gyms in that country (e.g. reps, sets, rest). Difficulty labels must stay very short.")
    result = dict(existing)
    items = list(todo.items())
    for i in range(0, len(items), 120):
        chunk = dict(items[i:i + 120])
        out = ask(system, chunk)
        for k, v in chunk.items():
            t = out.get(k)
            if isinstance(t, str) and placeholders(t) == placeholders(v):
                result[k] = t
            else:
                print(f"  [{lang}] placeholder mismatch for {k}, keeping English")
                result[k] = v
        print(f"  [{lang}] {src_dir}: {min(i + 120, len(items))}/{len(items)}")
    pl_out = {}
    if plurals:
        qty = PLURAL_QTY[lang]
        out = ask(system + f" For plurals, return for each key an object with quantities {qty} (CLDR rules for {name}), each keeping %d.",
                  {k: v for k, v in plurals.items()})
        for k, v in plurals.items():
            q = out.get(k) or {}
            pl_out[k] = {qq: (q.get(qq) if isinstance(q.get(qq), str) and "%d" in q.get(qq) else v.get("other")) for qq in qty}
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by scripts/translate.py; review welcome. -->\n<resources>\n')
        for k in strings:
            f.write(f'    <string name="{k}">{xml_text(result[k])}</string>\n')
        for k, q in pl_out.items():
            f.write(f'    <plurals name="{k}">\n')
            for qq, t in q.items():
                f.write(f'        <item quantity="{qq}">{xml_text(t)}</item>\n')
            f.write("    </plurals>\n")
        f.write("</resources>\n")


def translate_exercises(lang, force):
    name, _ = LANGS[lang]
    src = os.path.join(ROOT, "app/src/main/assets/exercises/en.json")
    dst = os.path.join(ROOT, f"app/src/main/assets/exercises/{lang}.json")
    en = json.load(open(src, encoding="utf-8"))
    have = {} if force or not os.path.exists(dst) else json.load(open(dst, encoding="utf-8"))
    todo = {k: v for k, v in en.items() if k not in have}
    system = (f"Translate this gym exercise library from English into {name} for the Myoza app. Return JSON with the same keys and structure. "
              "Translate name, shortName, setup, execution, commonMistake, cues and tutorial accurately and concisely; technique accuracy matters. "
              f"For 'machineName', write what people in gyms in {name}-speaking countries actually call this machine or exercise "
              "(often borrowed English names are used, e.g. in Italian 'Lat machine', 'Pulley basso', 'Panca Scott', 'Leg press 45°', 'Hip thrust machine'); "
              "do not translate literally if locals use a different term.")
    items = list(todo.items())
    for i in range(0, len(items), 8):
        chunk = dict(items[i:i + 8])
        out = ask(system, chunk)
        for k, v in chunk.items():
            t = out.get(k)
            have[k] = t if isinstance(t, dict) and t.get("name") else v
        print(f"  [{lang}] exercises {min(i + 8, len(items))}/{len(items)}")
        json.dump(have, open(dst, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    json.dump({k: have[k] for k in en}, open(dst, "w", encoding="utf-8"), ensure_ascii=False, indent=1)


if __name__ == "__main__":
    args = sys.argv[1:]
    langs = list(LANGS)
    only = None
    force = "--force" in args
    if "--langs" in args:
        langs = args[args.index("--langs") + 1].split(",")
    if "--only" in args:
        only = args[args.index("--only") + 1]
    for lang in langs:
        print("==", lang)
        if only in (None, "strings"):
            translate_strings(lang, "app/src/main/res", force)
        if only in (None, "wear"):
            translate_strings(lang, "wear/src/main/res", force)
        if only in (None, "exercises"):
            translate_exercises(lang, force)
    print("tokens in/out:", USAGE)
