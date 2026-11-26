# 0050. The tinted card colour is opaque and the same on both platforms

- **Status:** Accepted
- **Scope:** Cross-platform
- **Date:** 2026-11-29

## Context

The hint card ([design 0029](../design/0029-catalogue-contribution-hint.md)) and the store review card
([design 0035](../design/0035-store-review-prompt.md)) were tinted with a translucent accent: 12 % in light
mode and 20 % in dark mode on iOS, a tint computed in `tintedSurfaceColor()` on Android. The same shared card
now also draws every alert ([design 0036](../design/0036-onboarding.md)).

A translucent colour does not say what the user sees: the result depends on what lies under it. In dark mode
the same card came out nearly black on the iOS Dashboard, lighter and greyer on a sheet, and different again
on Android, whose screen background is not black. Each place needed its own base layer to compensate.

## Decision

The tinted card colour is one opaque role, `AccentSecondaryColor` on iOS and `accentSecondary` on Android:
`#E4F0ED` in light mode and `#1C302D` in dark mode.

This replaces the colour values of designs 0029 and 0035. Their other decisions stand.

## Consequences

- A card has the same colour on a screen, on a sheet, over a dimmed screen and on both platforms. No view
  puts a base layer under it or mixes it with a background.
- `tintedSurfaceColor()` on Android returns the role as it is. It covers the hint card, the prompt card with
  its alerts, and the Dashboard day strip. The iOS day strip stays Liquid Glass.
- The colour no longer adapts to its surroundings. A new background that it does not read well on needs a new
  value or a new role, not an opacity.
