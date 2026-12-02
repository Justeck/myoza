# recipe-scrapers and ingredient-parser (open source)

| | recipe-scrapers | ingredient-parser |
|---|---|---|
| Repo | github.com/hhursev/recipe-scrapers | github.com/strangetom/ingredient-parser (PyPI `ingredient-parser-nlp`) |
| Licence | **MIT** | **MIT** (model and NLTK tagger data downloaded at first run; check training-data terms before shipping the model) |
| What | Site-specific readers for hundreds of recipe sites (~670 modules) plus schema.org fallback | CRF model that turns an ingredient sentence into name, amounts (ranges, nested sizes), unit, preparation, comment |

## Test (O, 2 Dec 2026, 7 English lines)

All parsed correctly:
- "2 cups all-purpose flour, sifted" → flour · 2 cup · sifted.
- "1 (14 oz) can chickpeas, drained and rinsed" → chickpeas · 1 can + 14 oz · drained and rinsed.
- "3-4 cloves garlic, minced" → garlic · 3–4 cloves · minced.
- "½ tsp smoked paprika" → ½ teaspoon.
- "200g Greek yogurt (2% fat)" → 200 g (fat note kept in the name).
- "salt and pepper to taste" → two names, no amount.
- "1 1/2 lbs boneless skinless chicken thighs" → 3/2 pound.

## Ideas for Myoza

- **R-ING1** Use ingredient-parser in `scripts/build_recipes.py` (recipe-pack pipeline, runs on the PC) for
  deterministic ingredient parsing before nutrition matching. Measure against the current parser. English only;
  Myoza's other 8 languages keep the current approach.
- **R-ING2** (optional) A server-side parse endpoint for recipe-link imports when the on-device schema.org parser
  can't split an ingredient line (Python Workers or a small container), only if on-device accuracy proves
  insufficient. recipe-scrapers would cover sites without schema.org markup, for **personal imports only**
  (existing rule: never redistribute third-party recipes).
