# Design: Default macro split by weight and activity

- **Status:** Implemented — partly outdated (the muscle checkbox is a switch), current state: [ARCHITECTURE](../ARCHITECTURE.md) § 3.3
- **Scope:** Cross-platform
- **Date:** 2026-11-30

## Context and scope

[Design 0030](0030-daily-goals.md) starts the split of a new daily goal at a fixed 20 / 50 / 30 %
(protein / carbs / fat). Protein therefore grows with the calories, not with the body weight. This document
extends the *Prefill* rule of design 0030: once the estimate exists, the suggested split follows the user's
weight, height, activity level, whether they train for muscle, and whether the kcal goal is a losing one.

It also adds two pieces of copy to the daily goal screen, which design 0030 ruled out (*Non-goals*): the muscle
checkbox and a hint that marks the editable values. It also widens the rule of design 0030 for when the estimate
replaces the kcal goal (see *The kcal goal follows the body data*), because the suggested protein depends on whether
that goal is a losing one. Nothing else in design 0030 changes.

## Goals

- The suggested protein is set in grams per kilogram of body weight, by activity level and muscle focus.
- People with obesity are not suggested protein for their whole body weight.
- The split is a prefill only: it never overwrites a value the user entered, nor a saved goal.
- Both clients suggest the same split from the same shared function.
- The user can see at a glance which values on the screen they can edit.

## Non-goals

- Asking for the kind of sport (strength, endurance, contact). The checkbox asks for the goal, not the sport: a
  boxer who wants to keep strength while making weight ticks it, a recreational one does not.
- Protein above 2.4 g/kg. The 2.2–3.1 g/kg range is for lean athletes in a hard deficit; the app offers at most
  −10 %. Higher intake is the user's own choice, entered by hand.
- A minimum fat intake in g/kg.

## Design

### The kcal goal follows the body data

Design 0030 replaces the kcal goal when the sex or the activity changes, but the birth year, the height and the
weight only once, when the estimate first appears. A goal left behind by an earlier weight then reads as a losing one:
a 1990-born, 180 cm man at light activity gets 2 269 kcal at the default 70 kg, which at 100 kg is below the −5 %
variant.

- **A change of the sex, birth year, height, weight or activity** writes the kcal of the variant the slider shows,
  once the estimate exists. It replaces a typed number and the goal of an active entry too, as the sex and the
  activity already do. In grams mode the grams are rescaled to the same split.
- **Opening a picker on an unset value** sets its default, so it is such a change.
- **The latest body weight prefilled on appearing** is not the user's change: a saved or typed kcal goal stays. It
  still replaces the untouched reference prefill (design 0030), and a kcal goal that equals a variant of the default
  70 kg of a wheel the user opened but has not moved follows it to the new weight.
- **The muscle checkbox** changes only the macros (see *The muscle checkbox*).

### Protein per kilogram

| Activity level | Description in the app | Unchecked | Checked, maintaining or gaining | Checked, losing |
|---|---|---|---|---|
| sedentary | Desk job, little exercise | 1.2 | 1.6 | 2.0 |
| light | Desk job, training 1–3× a week | 1.4 | 1.8 | 2.2 |
| moderate | Training 3–5× a week | 1.6 | 2.0 | 2.4 |
| high | Training 6–7× a week | 1.8 | 2.2 | 2.4 |
| very high | Physical job plus training | 1.8 | 2.2 | 2.4 |

Rationale, from the Institut moderní výživy sources below:

- **Unchecked** stays in the range for the general public, seniors and recreational athletes (1.2–1.6). The top
  levels get 1.8 for high-volume endurance training, whose recommendations reach about 2 g/kg.
- **Checked** spans the strength range 1.6–2.2 by training frequency. 2.2 is also the safe upper bound for
  healthy people.
- **Checked, losing** follows the 2.2–3.1 g/kg range for athletes in a deficit, kept at its bottom because the
  app's deficit is mild (−5 / −10 %).
- **High and very high are equal.** A physical job raises the energy need, which the activity factor already
  covers, not the protein need. Above about 2 g/kg protein has no further effect on muscle protein synthesis in
  natural athletes.
- Losing without the checkbox uses the same g/kg as maintaining: the same grams already make a larger share of a
  smaller kcal goal.

### Formula

- `referenceWeightKg = min(weightKg, 27 × (heightCm / 100)²)` — the weight at BMI 27.
- `proteinKcal = min(gPerKg × referenceWeightKg × 4, 0.35 × kcal)`
- `fatKcal = 0.30 × kcal`
- `carbsKcal = kcal − proteinKcal − fatKcal`, so at least 35 % of the kcal
- The three shares are rounded to whole percent summing to 100 with `roundedToHundred`, in the order protein,
  carbs, fat.
- The rounding is accepted: a share can be off by almost one percentage point, so the grams shown can differ from
  g/kg by up to about 1 % of the kcal goal / 4 (5 g at 2 000 kcal, 9 g at 3 500 kcal).

**Reference weight.** The sources count g/kg of total body weight, but for obesity they count it from lean mass,
which the app does not know. Capping the weight at BMI 27 is a heuristic standing in for lean mass. It is set
above BMI 25 so that muscular people with a slightly higher BMI are not cut: a 92 kg, 188 cm man (BMI 26) keeps
his 92 kg. A muscular person above BMI 27 gets less than their weight implies and adjusts the grams by hand; the
cap is kept for them too, because a beginner with obesity can tick the muscle focus as well, and gets
2.4 g/kg.

**Losing.** The kcal goal is a losing one when it is at or below the kcal of the −5 % variant
(`goalVariants`, so the BMR floor applies). A typed kcal goal between the −5 % variant and maintaining counts as
maintaining. Without an estimate there are no variants and no suggestion (see below).

**Examples.**

- A 90 kg, 180 cm, 40-year-old man, sedentary, unchecked, at −10 % (1 976 kcal): reference weight 87.48 kg,
  protein 1.2 × 87.48 = 105 g = 420 kcal = 21.25 %, fat 30 %, carbs 48.75 %. Suggested: **21 / 49 / 30**.
- A 92 kg, 188 cm man born in 1991, moderate activity, maintaining (2 984 kcal): unchecked 1.6 × 92 = 147 g,
  **20 / 50 / 30**; checked 2.0 × 92 = 184 g, **25 / 45 / 30**; checked at −10 % (2 686 kcal)
  2.4 × 92 = 221 g, **33 / 37 / 30**.
- A 130 kg, 175 cm person, sedentary, losing at 2 000 kcal: reference weight 82.69 kg, 99 g, **20 / 50 / 30**.
  Without the cap it would be 156 g (31 %).

The g/kg values belong to `MacroKit.ActivityLevel`, the split is `MacroKit.suggestedSplit`.

### The muscle checkbox

- A checkbox **"Cvičím, abych nabral/a nebo udržel/a svaly"** in the *Tvoje týdenní aktivita* section, inside its
  card, below the activity slider and the description of the chosen level.
- **Saved with the goal** as `is_muscle_focused` (optional bool) in the goal entry, next to the calculator
  inputs, so the screen opens as the goal was saved. It is read from the latest entry with a profile, like the
  activity level, and is off when the field is absent. Ending a goal on the day it was saved keeps it. A client
  that does not know the field drops it when it saves a goal; the checkbox then opens off.
- **Shown with an active goal too**: a user does not have to end a goal to set the next one at once. It is hidden
  only while the activity section is collapsed, like the slider.
- **Flipping it always overwrites the macros** with the suggested split from the current inputs, with and without
  an active goal, an edited split and the grams mode included: it is an explicit request for a suggestion. The
  kcal goal does not change. Without an estimate or with the kcal goal outside 500–10 000 it changes nothing.
  In the grams mode it writes the grams of the
  suggested split at the current kcal goal (kcal × share ÷ 4 / 4 / 9, rounded as the switch from percent to grams
  rounds them).
- **Without an active goal**, in the split mode, the written split is a prefill (rule 5 below): it is not an
  unsaved change, so it neither enables Save nor raises the unsaved-changes prompt, and it counts as the last
  suggested split (rule 4).
- **With an active goal** the checkbox and the macros differ from the saved goal, so it is an unsaved change and
  enables Save, even when there is no estimate and the macros stay. A
  change of activity, weight or height still does not recompute the split of an active goal (rule 1), although it
  replaces its kcal goal.

### Editable values marked with `*`

- A green `*` (the accent colour) at the top left of the number of each editable value in the goal card: the kcal
  field *Nový cílený denní příjem* and the three macro fields (protein, carbs, fat), in both the percent and the
  grams mode.
- Directly below the *Tuky* row, a line in the same style and size as *"Je to jen odhad, skutečný výdej se může
  lišit."*: **"Hodnotu označenou * lze ručně editovat."**, its `*` in the accent colour.
- Both are always shown, an active goal included: the fields are always editable.
- Both are hidden from screen readers, which announce a field as editable on their own: a spoken hint would point at
  a mark that is never read.

### When the split is recomputed

1. **Only without an active goal**, like the kcal prefill. A saved split is never overwritten, not even when a
   returning user changes the activity. The one exception is flipping the muscle checkbox (see *The muscle checkbox*).
2. **Only once the estimate exists** (birth year, height and weight), the same trigger that replaces the
   reference kcal. Before that the split stays 20 / 50 / 30.
3. **Every time the kcal goal, the weight, the height or the activity changes, while the split is untouched.**
   The kcal goal changes through the slider, the activity or the body data, typing, and the prefill. A
   typed kcal goal does not lock the split: the kcal are the user's, the split still follows. While the kcal goal
   is empty or outside 500–10 000, the split does not change.
4. **The split is untouched** when the mode is split and the three values equal either 20 / 50 / 30 or the last
   suggested split. Comparing with 20 / 50 / 30 alone is not enough: after the first recomputation the split
   would already look edited.
   - Changing a percent (field or `−` / `+`) stops the recomputation. Putting back exactly the suggested or the
     default values makes the split untouched again.
   - The rescale of an edited split to 100 % on a slider move keeps it edited, even when the result equals the
     suggested or the default values.
   - Switching to grams stops it for as long as the screen is open, also after switching back.
   - Flipping the muscle checkbox is not bound by this rule (see *The muscle checkbox*).
5. **A prefill is not an unsaved change.** It neither enables Save nor raises the unsaved-changes prompt.

The repair of an invalid split on a slider move that restores 20 / 50 / 30 (a missing or all-zero percent)
leaves an untouched split, so the suggestion applies to it at once.

## Copy

| Key | cs | sk | en |
|---|---|---|---|
| `goals_muscleFocus` | Cvičím, abych nabral/a nebo udržel/a svaly | Cvičím, aby som nabral/a alebo udržal/a svaly | I train to build or keep muscle |
| `goals_editableHint` | Hodnotu označenou * lze ručně editovat. | Hodnotu označenú * možno ručne upraviť. | A value marked with * can be edited by hand. |

## Alternatives considered

- **One row of g/kg without a checkbox** (1.2 / 1.4 / 1.8 / 2.0 / 2.0). Rejected: one number per level has to sit
  between the general public and strength athletes and fits neither.
- **Asking for the kind of sport.** Rejected: the recommended ranges of strength, team and endurance sports
  overlap, and people cannot place mixed sports (boxing, CrossFit). The goal is something everyone knows.
- **Pavel Samek's practice of 3 g/kg and more.** Rejected as a default: it fits bodybuilders in preparation, a
  small part of the app's users. With the 35 % cap the formula could not even reach it in a deficit.
- **g/kg of total body weight for everyone.** Rejected: a 130 kg sedentary person would be suggested 156 g.
- **A minimum fat intake in g/kg.** The sources do not give one.

## Cross-cutting concerns

- **Migration:** none; saved goals are not touched, and one without `is_muscle_focused` reads as unchecked. The
  Firestore rules allow any field of the user's own documents, so they do not change.
- **Privacy:** one new stored bool in the user's own goals document.

## Risks

- **The BMI 27 cap is a heuristic**, not a source's rule. It under-suggests for very muscular people, who adjust
  the grams by hand.
- **A jump at the −5 % boundary:** with the checkbox ticked, protein steps from the maintaining to the losing column
  there.

## Implementation notes

For the implementer, who has no other context. Commits: MacroKit + docs, then iOS, then Android (root
`CLAUDE.md`, *Monorepo*). MacroKit changes, so build and test both clients.

**MacroKit** (`MacroKit/src/commonMain/kotlin/Goals.kt`)

- `ActivityLevel` (line 12) keeps `factor`; replace `proteinGramsPerKg: Double` with three values (unchecked /
  checked / checked and losing) and a function `proteinGramsPerKg(isMuscleFocused: Boolean, isLosing: Boolean)`
  that returns the right one (losing without the checkbox = unchecked).
- Add `private const val PROTEIN_REFERENCE_BMI = 27.0` with the other file-level constants (lines 8–10).
- Add `fun isLosingGoal(kcal: Double, variants: List<GoalVariantKcal>): Boolean` — `kcal <=` the kcal of the
  variant with `percentChange == -5`.
- `suggestedSplit` (line 48) becomes
  `suggestedSplit(weightKg, heightCm, activityLevel, isMuscleFocused, isLosing, kcal)` and uses the reference
  weight.
- `MacroKit/src/commonTest/kotlin/GoalsTest.kt` lines 60–78: replace the g/kg test with the whole table, update the
  vectors, and add tests for the BMI cap (130 kg / 175 cm above), the checkbox columns, losing only mattering with
  the checkbox ticked, and a kcal between the −5 % variant and maintaining not being losing. Vectors (weight, height,
  level, checkbox, losing, kcal → split): 90/180/sedentary/off/–/1976 → 21/49/30; 90/180/light/off/–/2516 → 19/51/30;
  60/180/very high/off/–/2508 → 17/53/30; 90/180/sedentary/off/–/1200 → 35/35/30;
  200/180/very high/off/–/1500 → 35/35/30; 92/188/moderate/on/no/2984 → 25/45/30;
  92/188/moderate/on/yes/2686 → 33/37/30; 90/180/moderate/on/no/2400 → 29/41/30;
  90/180/moderate/on/yes/2400 → 35/35/30 (capped); 130/175/sedentary/off/yes/2000 → 20/50/30.

**iOS** (`iOS/Kalorie/Features/DailyGoals/`)

- `DailyGoalsViewModel.swift`: add `@Published var isMuscleFocused`, set in `init` from the profile entry. `suggestedSplit(kcal:activityLevel:)` (line 327) also needs `heightCm` (line 58),
  the checkbox and `isLosingGoal(kcal, estimate.variants)`; its guard already requires `estimate`. The second caller
  at line 571 passes the same. A height change must trigger `applySuggestedSplit()` if it does not yet. The checkbox
  is part of the inputs used for the unsaved-changes comparison; without an active goal a flip updates the initial
  inputs too. `DailyGoalDomain`, `DailyGoalEntryDTO` and `SaveDailyGoalUseCase` (the same-day end) carry it.
- A change of the checkbox takes its own path: compute the split from the same inputs without the `hasActiveGoal`
  and `hasSwitchedToGrams` guards and without the untouched check, then write it as percents (percent mode) or as
  grams (grams mode). Without an active goal, in the percent mode, it is also stored as `suggestedPercentSplit`
  and the split of the initial inputs is recomputed with the checkbox, so Save does not enable. With an active
  goal neither happens, so Save enables through the existing comparison.
- `DailyGoalsView.swift`: a `CheckboxRow` as the last row of `activityRows` (line 313), below `activityDetail`. The
  `*` in `macroRow` (rows at lines 196–198) and in the kcal `numberRow` (line 567). The hint right after the fat
  `macroRow` (line 198), styled like the disclaimer at lines 160–166 (accent dot, `.caption`, secondary).
- `KalorieTests/DailyGoalsViewModelTests.swift` lines 1135–1272: recompute the expected splits (the SUT is 90 kg,
  180 cm, so the cap applies: line 1146 becomes 21/49/30, very high at 4 000 kcal 16/54/30, then 60 kg 11/59/30).
  New tests: flipping the checkbox recomputes an untouched split; without an active goal it overwrites an
  edited split, writes grams in the grams mode and is not an unsaved change; a height change recomputes; with an active goal it overwrites an edited split,
  writes grams in the grams mode and enables Save; with an active goal a change of activity still leaves the split
  alone.

**Android** (`Android/app/src/main/java/antoni/kalorie/features/dailygoals/`) — port of the iOS change, same names.

- `DailyGoalsViewModel.kt`: `_isMuscleFocused` / `isMuscleFocused` + `onMuscleFocusChanged`;
  `suggestedSplitFor` (line 618) and `adoptWeightPrefill` (line 630) as on iOS; height is `_heightCm` (line 73).
- `DailyGoalsView.kt`: a `CheckboxRow` below the level description in the activity card (line 565), shared with the
  confirmation in the kcal-outside-range card. The `*` in `MacroRow`
  (lines 405–424) and the kcal row (line 632). The hint as `BulletCaption` after the fat `MacroRow` (line 424).
- `app/src/test/.../DailyGoalsViewModelTest.kt` lines 1217–1350: the same updates and new tests as iOS, same names.

**Strings:** add the two keys of *Copy* to `localisation/strings.json` next to the other `goals_*` keys, run
`npm run generate-strings` in `scripts/`, add the accessors to `iOS/Kalorie/Resources/Localization/L10n.swift`
(next to line 463).

**Docs:** `docs/ARCHITECTURE.md` line 1101: "follows the kcal goal, the weight and the activity" → "follows the
kcal goal, the weight, the height and the activity", plus a sentence that flipping the muscle checkbox overwrites the
macros in every state.

**Verify by hand** (no test covers it): the `*` sits at the top left of the number and does not shift the
fields' alignment, in both modes, light and dark, on both platforms; the checkbox is hidden only with the activity
section collapsed; flipping it on a fresh profile changes the split and does not enable Save; flipping it on an
active goal changes the macros and enables Save; flipping it in the grams mode changes the grams.

## Sources

- Institut moderní výživy, *Bílkoviny = stavební kameny těla*, 7. 1. 2024, no author shown:
  <https://institutmodernivyzivy.cz/bilkoviny> — general public, seniors and recreational athletes 1.2–1.6 g/kg;
  strength 1.6–2.2; athletes in a deficit 2.2–3.1; above ~2 g/kg no further effect in natural athletes; safe up to
  2.2 for healthy people; for obesity count from lean mass.
- Mgr. Jan Stuparič, Institut moderní výživy, *Jaký je optimální příjem bílkovin ve vytrvalostních sportech?*,
  8. 11. 2021: <https://www.institutmodernivyzivy.cz/prijem-bilkovin-vytrvalostni-sporty/> — endurance from about
  1.2, recommendations reaching 2, up to 2.5 for ultra-endurance or caloric restriction; elite football 1.6–2.2.

## Outcome

*Filled in once after shipping.*
