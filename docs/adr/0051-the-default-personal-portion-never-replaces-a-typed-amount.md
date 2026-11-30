# 0051. The default personal portion never replaces a typed amount

- **Status:** Accepted
- **Scope:** Cross-platform
- **Date:** 2026-11-29

## Context

Step 2 of [ADR 0030](0030-first-quantity-picker-option-is-the-preselected-unit.md) moves the
selection to the first personal portion once personal portions resolve, "only while the user has
not touched the picker", and resets the quantity to `1`.

The quantity field is editable before the portions arrive. A user who typed `250` grams during a
slow load got `1 × 1 slice (40 g)` instead, because typing does not touch the picker. The step also
has no notion of having already happened: the portions are loaded every time `onAppear` runs, which
on iOS includes returning from a pushed screen, so a quantity changed after the preselection went
back to `1`.

Confirming the quantity takes time too, because the meal types are loaded first. Portions that arrived
in that window changed the amount after the user had confirmed it. The screen showed `100 g` and
`1 × 1 slice (40 g)` was logged, or was left on the screen for the next try if the save failed.

## Decision

Step 2 of ADR 0030 applies only when all of these hold:

1. the user has not picked a unit,
2. the user has not edited the quantity,
3. no earlier load of the personal portions has succeeded on this screen,
4. no confirmation of the quantity is in progress.

A load that fails or is cancelled does not count for the third condition, so a later successful load
may still preselect the portion on an untouched screen. A successful load that returns no portions
does count, and so does a load that did not preselect because of the fourth condition.

A confirmation saves the amount the screen showed when the user confirmed it. A client must read it
before the first suspension.

Only an edit made by the user counts for the second condition. A client must report it from the
input control, not by observing the quantity, which the screen also writes itself.

The rest of ADR 0030 is unchanged.

## Consequences

- When the quantity was edited, the unit stays as it was too. The first personal portion is still the
  first option in the list, so ADR 0030's "the first option is the preselected unit" does not hold on
  such a screen. The typed amount matters more than that invariant.
- A first portion added from the portion manager on a screen that had none is not preselected.
- On iOS the edit is reported through a wrapped `Binding` of the text field. `.onChange` of the text
  also fires when the screen rewrites the text, the same trap ADR 0030 describes for the unit.
