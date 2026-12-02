# Myoza managed AI: cost benchmarks

_2 Dec 2026. Prices: the gateway's default table (USD per 1M tokens: luna 0.10/0.50, sol 2.0/10.0, astra 5.0/25.0; €1 = $1.087). Managed plan allowance €2.03/month (€3.99 − VAT 22% − 15% store fee − €0.25 ops − €0.50 target contribution)._

Measured rows come from settled gateway requests (`usage` table, D1); the rest are estimates from typical prompt sizes and are re-checked against real usage in the owner console (Costs).

## Per request (Economy tier; nuanced tasks use the balanced model)

| Task | Model | Tokens in/out | € per request | Source |
|---|---|---|---|---|
| Coach message | luna | 1,544/83 | 0.0002 | measured (2 calls) |
| Describe a meal (when the local parser is unsure) | luna | 239/114 | 0.0001 | measured |
| Exercise question | luna | 327/140 | 0.0001 | measured |
| Daily pre-workout brief | luna | 1,500/150 | 0.0002 | estimate |
| Meal photo | sol | 1,700/300 | 0.0059 | estimate (vision ~1,100 image tokens) |
| Post-workout report | sol | 3,500/900 | 0.0147 | estimate |
| Weekly / Monday report | sol | 6,000/1,500 | 0.0248 | estimate |
| Gym-plan review | sol | 4,000/3,000 | 0.0350 | estimate |
| Programme design | sol | 5,000/6,000 | 0.0644 | estimate (incl. reasoning) |

## Monthly scenarios

| Scenario | What it means | € / month | Share of allowance |
|---|---|---|---|
| Light | chat a few times a week, reports after training, no meal photos | 0.32 | 16% |
| Typical | one meal photo a day, coach chat most days, all reports | 0.60 | 29% |
| Heavy | 3 meal photos a day, daily chat, plan reviews | 1.19 | 59% |
| Extreme | 10 meal photos a day, constant chat | 2.87 | 141% |

## Reading the numbers
- Light and Typical users stay well inside the allowance; the contribution target (≥ €0.50/month) holds.
- Heavy users use most of it; the allowance bar in Settings shows "about N meal photos left", and nothing is charged automatically when it runs out (credit packs at cost, own key, or wait for renewal).
- Extreme use exceeds the allowance by design; per-minute, per-day and global caps in the gateway stop runaway cost, and extra use needs credits.
- Meal photos dominate nutrition cost; the local parser handles simple descriptions for free, and logging by search, barcode, label OCR, repeats and recipes never uses AI.
- On-device first: food search, barcode/label OCR, recipe engine, suggestions, week plan, targets and progression run locally; AI is used for interpretation, photos and conversation only.
