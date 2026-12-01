# Asset manifest & rights

| Asset | Source | Licence / rights |
|---|---|---|
| Exercise demonstrations (20 animated scenes, ~46 exercises via aliases) | Original Myoza code: `core/designsystem/demo/` (parametric vector rig + machine drawings) | Owned by the project; no third-party content |
| App icon, mark, notification icon | Original vector drawables (`res/drawable/ic_*`) | Owned |
| Inter (variable) | Google Fonts / rsms | SIL OFL 1.1 — `core/designsystem/src/main/assets/licenses/Inter-OFL.txt` |
| Barlow Condensed | Google Fonts / Jeremy Tribby | SIL OFL 1.1 — `.../BarlowCondensed-OFL.txt` |
| Material Symbols (icons-extended) | Google | Apache 2.0 |
| Exercise texts (EN) | Written for Myoza | Owned |
| Translations (8 languages) | Generated with OpenAI API via `scripts/translate.py`, owned output | Owned; native-speaker review recommended before public release |

Higgsfield: not used. The vector rig gave accurate, consistent, offline, rights-clean demonstrations at zero cost, which suited the brief ("accuracy over spectacle", limited credits). Higgsfield remains an option for marketing art; no credits were spent.

## Demo accuracy review
Each demo was checked at start/mid/finish frames in the debug **Demo gallery** (Settings › Developer tools). Corrections made: ab-crunch arm position, hip-thrust and leg-press hand placement, shoulder-press start position. Exercises sharing a movement pattern reuse a dedicated scene and the app labels this ("shows the closely related movement pattern").
