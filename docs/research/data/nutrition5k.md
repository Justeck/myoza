# Nutrition5k meal-photo test set

- **Source:** Google Research, Nutrition5k (CVPR 2021), https://github.com/google-research-datasets/Nutrition5k
- **Licence:** CC BY 4.0, verified 2 Dec 2026 in the repository README. Commercial use allowed; cite the paper.
- **What we use:** 26 dishes from the official RGB test split. Each has an overhead photo (640×480) and a lab answer
  key: total kcal, grams, protein/carbs/fat, and per-ingredient grams.
- **Selection rules:** 3–10 ingredients, 150–700 g, ≥150 kcal, first ingredient varied (seed 7).
- **Location (not committed):** `~/.myoza/research/nutrition5k/` (`photos/`, `answer_key.json`). On the research
  emulator: `/sdcard/Pictures/Nutrition5k/`.
- **Protocol:** each photo-logging app (Cal AI, SnapCalorie, Foodvisor, MacroFactor, MyFitnessPal, Myoza) gets the same
  26 photos from the gallery with no manual correction. Record kcal and macros, then report the mean absolute error
  (MAE) in kcal and %, the bias (over/under), and errors for calorie-dense items such as nuts, oils and sauces.
- **Caveats:** cafeteria dishes photographed from directly above under lab lighting, so real phone photos are harder.
  Repeat a few with S24 camera photos later.
