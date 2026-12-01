# Design: Onboarding

- **Status:** Implemented in `d079094f` (iOS) and `503039ec` (Android)
- **Scope:** Cross-platform, iOS, Android
- **Date:** 2026-11-26

## Context and scope

A new user lands on an empty Dashboard. The two features that make it useful beyond a food log, the
daily goal ([design 0030](0030-daily-goals.md)) and body weight tracking
([design 0028](0028-body-weight-tracking.md)), are discoverable only through the Dashboard circles and
the Settings sheet. Nothing asks for them up front.

This document adds a one-time onboarding that opens with a welcome screen and then asks for the daily
goal, with the body weight as part of the body data. It reuses the sections of the existing goals screen;
it adds no new way to enter either. Its boundary is the decision of what
to show, the welcome screen, the onboarding chrome around the reused sections, the skip alert, and one
new field in `settings/app`.

**Departure from design 0030.** Design 0030 says "First run uses the same screen, not a wizard." The
onboarding departs from that: the goals screen asks for body data, activity and the goal on one screen,
which is too much at once for someone who has just installed the app. The onboarding shows the same
sections split over two screens, body data and activity first, the daily goal second. It is still not a
second goal form: both screens are the goals screen's own sections driven by one shared state, and Save
writes the same single goal entry. The goals screen opened from the Dashboard circle stays as design 0030
describes it.

## Goals

- Every account, new and existing, passes the onboarding at most once, on any number of devices.
- An account without a goal gets the onboarding (body data, then the goal). An account with a goal never
  gets it, whether or not it has a body weight.
- The user knows what is coming before the first question: a welcome screen says what is about to be set
  up, and that every step can be skipped and everything changed later.
- No screen asks for more than one topic: body data with activity, and the daily goal, are separate
  screens.
- The goal can be skipped from either step. Skipping explains what is lost and where to set it later, and
  that explanation is read in full by VoiceOver / TalkBack before the user can confirm the skip.
- No Firestore read is added: the decision uses only what the Dashboard already reads on launch.
- The Dashboard never renders and is then covered by the onboarding.
- The rule that decides which steps to show is implemented once, in KMP, for both clients.

## Non-goals

- A feature tour (paged screens presenting the app's features). The welcome screen introduces the
  onboarding, not the app.
- Telling a new account from an existing one. The welcome is worded so it fits both (see *Welcome
  screen*); telling them apart would need a read the decision does not have.
- A Dashboard card reminding a user without a goal to set one. Considered and dropped by the owner.
- Asking the user to sign in. That is the sign-in spotlight ([design 0017](0017-sign-in-spotlight.md)).
- A per-step record of what the user did. Whether a goal exists is read from the data.
- Importing weight from Apple Health / Health Connect.
- Offline behaviour. The app is online-only.

## Design

### State: `onboarding_state` in `settings/app`

One new optional field in `users/{uid}/settings/app` (`AppSettingsDTO`):

| Value | Meaning |
|---|---|
| absent | Onboarding has not been resolved for this account |
| `"completed"` | The user saved the goal in the onboarding, or the account already had one |
| `"skipped"` | The user skipped the goal from a step |

- The field records how the onboarding ended, not what the account contains. Whether a goal exists is
  always read from `settings/goals`, so the field never goes stale when the
  user later sets a goal from Settings.
- **A present but unknown value reads as resolved**, unlike the project's usual "unknown enum reads as
  absent". Reading it as absent would show the onboarding again to every user of an older client the day
  a newer one writes a value it does not know.
- Written with `mergeAsync`, like every other `settings/app` field, so a client never erases fields it
  does not know.
- `backend/firestore.rules` lets the owner write anything under `users/{uid}/**` without a field check,
  so no rules change and no rules deploy is needed.

Existing accounts have no field, so the release resolves every account once, and the data
decides whether it sees the onboarding (below).

### Deciding what to show

Inputs, all from the Dashboard's first load on today (design 0028 *Loading*, design 0030 *Storage*):

- `onboarding_state` from `settings/app`.
- **Has goal**: the goal history from `settings/goals` has **at least one entry, including an ended
  one** (no `kcal_goal`). A user who ended their goal turned it off on purpose; asking for it again would
  be in the way.

The body weights are not an input.

| `onboarding_state` | Has goal | Result |
|---|---|---|
| present (any value) | – | nothing |
| absent | no | welcome, body data step, goal step |
| absent | yes | nothing; write `"completed"` silently |

Two shared pure functions in MacroKit, next to `Goals.kt`, with JVM tests, per
[ADR 0039](../adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md). Their inputs are
primitives; the results are MacroKit's own small enums, the same stretch of ADR 0039 decision 1 that
`ActivityLevel` already makes:

- `onboardingStart(state: String?, hasGoal: Boolean)` → *none* / *goal* / *resolveSilently*. *goal* opens
  the onboarding (welcome, body data step, goal step); the welcome is the clients' part of it and needs no
  value of its own.
- `onboardingOutcome(anyStepSkipped: Boolean)` → *completed* / *skipped*, with the wire strings.

### When it is decided

1. The decision waits for the first answer of the version gate
   ([design 0026](0026-minimum-supported-version.md)) in the launch. The gate check runs in parallel with the
   reads below, and only the decision waits for it. When the answer is "update required", nothing is decided
   and nothing is written: the update screen replaces the app. The launch stays undecided: when the minimum is
   lowered meanwhile, the Dashboard behind the update screen loads again and decides as on a cold launch, on
   both platforms. iOS creates a new Dashboard for that, Android shows the one that waited, so a Dashboard must
   not count a first load as completed while its launch is undecided, or it would stay on the loading state.
   A failed gate read counts as an answer, as the gate never blocks on its own
   failure, but only when no other gate check is still running: two checks can overlap at launch, and the one
   still running may require the update. A successful read answers at once. Once the gate has answered, later
   checks on foreground do not make a launch wait again.
   While an anonymous-to-account merge (design 0028) is running, the Dashboard created for the signed-in
   account stays in the loading state and reads `settings/app`, `settings/goals` and the weights only after
   the merge has finished. Deciding earlier could ask for a goal that is about to arrive, and a silent
   `"completed"` could create `settings/app` before the merge, which would then drop the anonymous settings.
2. On a cold launch, the Dashboard shows a **full-screen loading state** instead of its content until
   `settings/app`, `settings/goals` and the weights on or before today of its first load have completed. The
   rule does not use the weights; the launch waits for them so the weight circle is filled when the
   Dashboard appears. It reuses the Dashboard's own first load; the onboarding issues no reads.
3. The result is either the Dashboard, or the onboarding presented full screen over it before any
   Dashboard content was visible.
4. The decision is made **once per cold launch**, and again for the new Dashboard a sign-in to another
   account creates. Foreground and pull-to-refresh never open the onboarding, so it cannot appear over a
   Dashboard the user is already using. While the onboarding or the *Farewell* is up, the foreground refresh does nothing. A failure of the
   Dashboard's first food load that arrives while the onboarding or the *Farewell* is up shows no alert. Once the
   *Farewell* is gone, the Dashboard refreshes once if that load failed, or if the day changed meanwhile and the
   Dashboard was following today; a failure that persists is reported then.
5. **The anonymous account that follows a sign-out or an account deletion gets no onboarding.** It is empty,
   but the person holding the phone is not new; they stay on the Dashboard. `SignOutUseCase` and
   `DeleteAccountUseCase` set a device-local flag before the identity changes. The decision ignores the
   onboarding while the flag is set **and the user is anonymous**, and writes nothing, so no state travels
   with a later merge. A signed-in account ignores the flag and is decided by its own data. The flag is
   never cleared: every later anonymous account on the device follows a sign-out or a deletion too.
6. **A failed read** of `settings/app` or `settings/goals` shows the Dashboard as today (the food load already reports connectivity) without
   the onboarding, and the decision is retried on the next cold launch. Blocking the app on an onboarding
   decision is worse than showing it one launch later. A failed weight read does not affect the decision.

Once the field is written, later launches still wait for the same three reads and the gate before showing
the Dashboard, because the field is only known after `settings/app` arrives. The reads and the gate check run
in parallel; the loading state lasts as long as the slowest of the three reads and the gate.

### Flow

The onboarding is one navigation stack presented full screen, with the welcome screen as its root. The
root has no close button; the onboarding ends only through the outcomes below.

Welcome → body data step → goal step.

The body data step and the goal step are one form split over two screens, so back navigation works
between them and back to the welcome.

**Skip** is a text button at the trailing end of the navigation bar, the same on the body data step and the goal
step. The welcome has none. While the goal is being saved, Skip is disabled on both steps,
since the user can go back from the goal step meanwhile: a skip never races the goal save,
which would otherwise store `"skipped"` for an account with a goal, or finish after the skip had closed the
onboarding.

**Step indicator:** the body data step shows *1 of 2*, the goal step *2 of 2*. There are always exactly
these two steps, so the count is never wrong, and it tells the user the second screen is the last one. The
welcome is not counted (it asks nothing).

#### Welcome screen

The welcome has no title and no list of steps; the navigation bar shows nothing.

- A scribble filled with a grain texture in the accent colour, with the handwritten greeting
  `onboarding_welcome_greeting` (*"Hi, I'm Kalorie"*) over it in white, in the Amatic SC Bold font. The font
  is a bundled asset under the SIL Open Font License; the licence text `AmaticSC-OFL.txt` ships with both
  apps. The greeting's size and side padding grow with the width of the scribble, so it fills the same part of
  it on a phone and on a tablet. The system text size does not change it. Not "Welcome": existing accounts see
  the onboarding once too, on the release that ships it.
- The message `onboarding_welcome_introGoal` (*"I'll help you keep track of what you eat. Now let's set
  your daily goal together."*).
- A footnote: *"Takes about a minute. You can skip any step and change everything later on the main
  screen."*
- One primary button, `onboarding_welcome_button` (*"Let's go"*), pinned to the bottom of the screen. It
  opens the body data step. The welcome offers no skip; every step does.

**Animation.** The scribble is drawn (2.5 s), then the greeting is written over it (1.5 s), then both pulse once
(0.35 s growing, 0.35 s back). 1 s later the message, the footnote and the button fade in (1 s). Until the
fade starts, the three cannot be read by VoiceOver / TalkBack and the button cannot be tapped. With Reduce
Motion on iOS, or the Android animator scale at 0, everything is shown at once. Going back to the welcome from
a step does not replay the animation.

Wording is finalised in localisation.

#### Body data step

Sections 2 (*Your body data*) and 3 (*Your weekly activity*) of the goals screen, unchanged in content,
including the "i" buttons. Both sections are expanded and have no chevron, as on the goals screen without
stored values. Fields already known from the latest goal entry or the latest weight are prefilled as on the
goals screen.

- **Continue** (primary) is pinned to the bottom of the screen, saves nothing and opens the goal step. It
  is disabled until the estimate can be computed: birth year, height and weight are set (sex and activity
  have defaults). This departs from design 0030, where the calculator is optional, so the goal step of the
  onboarding always shows the estimate and never the hint of missing fields. The goals screen opened from
  the Dashboard circle keeps design 0030's behaviour.
- **Skip** → the goal skip alert, as on the goal step; *Yes, skip* → write `"skipped"` and close. Nothing entered
  on this step is saved.

#### Goal step

Section 1 (*Current daily goal*) of the goals screen, unchanged in content: intake, the estimate with the
variant slider, the *Split | Grams* switch and the macros. The
*End goal* button is not shown: the step is only reached by an account without an active goal. *Save* is
pinned to the bottom of the screen the same way as *Continue* on the body data step. It stays at the bottom
while the keyboard is open, behind the keyboard, so it does not ride up with it. That
applies only to a docked keyboard tall enough to cover the whole button. Anything lower or not docked, such
as the shortcuts bar of a hardware keyboard or a floating keyboard, leaves the button on screen.

"Save" keeps design 0030's rule: it stays disabled until an input on either step differs from what the form
opened with, so accepting the prefilled intake untouched is not a saved goal. It writes one goal entry with
the calculator inputs of the body data step, and logs the weight of the body data step as today's body
weight entry unless today already has one. The onboarding happens today and its body data step cannot be
left without a weight, so that weight is today's weight whether it was moved, left on the wheel's start or
prefilled. This departs from design 0030's *Calculator weight* rule, which logs only an edited weight; the
goals screen opened from the Dashboard keeps that rule.

- *Saved* → write `"completed"` and close. There is no weight step after the goal: the body data step has
  already asked for the weight, and the save above logs it.
- *Skip* → nothing is written but the state. The body data, an edited weight included, are lost: apart from
  the weight, they are stored only in a goal entry (design 0030 *Storage*). Then the skip alert
  (below); *Yes, skip* → write `"skipped"` and close.

**Shared state.** Both steps are driven by the goals screen's own state (one instance for the onboarding),
not by a copy, so the estimate on the goal step follows the body data step, back navigation keeps what was
entered, and Save writes exactly what the goals screen would.

#### Writing the state

The state is the onboarding's last save. The write sends only `onboarding_state`, as does the silent
`"completed"` of *Deciding what to show*: a write of the whole document from an earlier snapshot of
`settings/app` could undo a change the user has made in Settings meanwhile. While it is in flight, a second
confirmation is ignored. A failed write shows the standard save error and
keeps the user on the screen they are on, so they can retry; the onboarding does not close with the state
unwritten. Once the goal is saved, every later finish writes `"completed"`, a confirmed skip included. A failed goal save behaves as it does on the goals screen today. After a successful
write the Dashboard's in-memory `appSettings` carries the new value, so no later reload can bring the
onboarding back.

#### Farewell

When the user leaves the onboarding, by saving or by skipping, the Dashboard appears dimmed (black at 40 %, the
dim of the skip alert) with a farewell drawn over all of it, the navigation bar included: a rubbing of its own,
a different figure from the welcome's scribble, filled with the same grain texture, with
`onboarding_finished_greeting` (*"Welcome"*) written over it. Its points are the owner's drawing
(`FrottageShape`), drawn in the order they were recorded. The drawing takes 2 s and the writing 1 s; the farewell
then stays for 1.5 s and fades out with the dim. It cannot be dismissed, and taps do not reach the Dashboard
underneath. With Reduce Motion it is shown drawn and stays for 1.5 s. VoiceOver
announces the greeting, and the Dashboard underneath is hidden from Android's accessibility services.

The silent `"completed"` and a launch that does not open the onboarding show no farewell. The sign-in
spotlight and the store review card wait until the farewell is gone, so a spotlight hidden under it does
not use up its weekly slot.

### Skip alert

The skip alert is the app's shared alert, `PromptAlert`, which replaces the system alert on every screen
(an alert that takes text, such as reporting incorrect food data, adds a multiline field to the card with the
button centred under it, and that button is disabled while the text is blank or too long; the keyboard's Done
button sits above the keyboard with the card right on top of it, and the screen under the alert does not show its own). It is a modal card over the dimmed screen with
the look of the store review card ([design 0035](0035-store-review-prompt.md)): both are built from one
shared card (`PromptCard`). The alert has one button, or two side by side and centred. An alert that can be
cancelled has an X in the top right corner instead of a *Cancel* button. Buttons
too long for one row are stacked. A destructive button is red. The texts of the buttons are those of
the system alerts it replaces. On iOS it is shown in a window of its own, so it covers the navigation bar
and sheets; on Android it is a Compose `Dialog`. Both dim the screen with black at 40 %. The card has the
opaque tint of [ADR 0050](../adr/0050-the-tinted-card-colour-is-opaque.md).

The skip alert has the *Cancel* X and the *Yes, skip* button:

- The title and body appear at once; *Yes, skip* is **disabled for 3 seconds**. A ring that fills over those
  3 seconds takes the button's place, and the button replaces it once the ring is full. VoiceOver / TalkBack
  read the ring as the disabled button. Neither Reduce Motion nor the Android animator scale changes the
  ring: it shows how long the wait still takes. No other alert has this delay.
- *Cancel* is **hidden for the same 3 seconds**: the ring is the only control, and the X and the button
  appear once it is full. *Cancel* returns to the screen underneath with nothing written; VoiceOver's escape
  gesture on iOS and the system back on Android do the same, as they cancel any alert that has the X. Both
  work during the delay too: it guards only the confirmation of the skip.
- The alert cannot be dismissed any other way (no tap outside).
- The card is modal for VoiceOver / TalkBack, and focus starts on the title and body read as one element.
  On iOS, Reduce Motion turns off the card's fade; on Android the dialog's transition is the platform's.
- When the button is enabled, **focus is not moved to it** and no layout-change announcement is posted.
  Reading the body takes longer than 3 seconds, and moving focus would cut it off.

**Its text.** Body (wording finalised in localisation): *"Without a daily goal you will not see
the daily circle or your macro progress. You can set a goal any time by tapping the goal circle on the main
screen."* Button: **Yes, skip**. The alert does not offer to enter the body weight: after skipping the goal, the
weight is logged only from the Dashboard badge.

### Anonymous user and the merge

`settings/app` is replayed by `MigrateAnonymousDataUseCase` only if the account has none (design 0028),
and `onboarding_state` follows the document without a field-level rule. This is enough because the
decision reads the data, not only the field:

- An account that already had `settings/app` keeps its own state. If it had none, it takes over the
  anonymous one, and a copied state means *none*. Without any state, a goal after the merge, the anonymous
  user's included, resolves silently.
- An account that ends up with neither `onboarding_state` nor a goal sees the onboarding again, which is
  correct for that account.

The new Dashboard the sign-in creates decides right after the merge. The decision waits for a running merge, see *When it is decided*.

`PendingMergeSnapshot` already carries `appSettings`; the new field decodes as absent from an older
snapshot like any optional field.

### Localisation

New strings in Czech, English and Slovak: the farewell greeting, the welcome screen (the greeting, the message, the
footnote, its button), *Continue* of the body data step, the titles of the body data step and the goal step, the
step indicator (*Step %d of %d*), the skip alert's title, body and buttons, the "Skip" button, and the accessibility label of the loading
state. The section headers, fields and "i" texts of the two steps are the goals screen's existing strings.

## Alternatives considered

- **Storing the state in `config/app`** (next to the minimum versions). Rejected: that document is global,
  one for all users, and the rules deny client writes to it.
- **A local flag (UserDefaults / DataStore) as the onboarding state.** Rejected: the onboarding would come
  back on a second device and after a reinstall, and the two clients would not share it. The flag of *When it
  is decided* is not the state; it only says where an anonymous account came from.
- **Writing `"skipped"` into the anonymous account created by a sign-out.** Rejected: a merge into an account
  without `settings/app` would carry it over and hide that account's onboarding.
- **A boolean `onboarding_shown`.** Rejected by the owner in favour of a state that tells a skip from a
  completion.
- **Per-step fields (`onboarding_goal`, `onboarding_weight`).** Rejected: what the account contains is
  already in the data, and two fields add combinations nobody reads.
- **A weight path: welcome and a weight step for an account with a goal but no weight.** Built first, then
  rejected by the owner: an account with a goal is a returning user and gets no onboarding. A goal does not
  imply a body weight entry (design 0030 lets a goal be saved without one), so such an account logs its
  weight from the Dashboard badge.
- **A skip alert without the 3-second delay.** Rejected by the owner: the point is that the explanation is
  read before it can be dismissed.
- **A greyed-out button, or nothing at all, for the 3 seconds.** Built first, then rejected by the owner:
  neither shows how long the wait still takes.
- **The system alert** (`UIAlertController` on iOS, as SwiftUI's `.alert` does not reliably enable a button
  while it is on screen; Material `AlertDialog` on Android). Built, then rejected by the owner in favour of
  the look of the store review card.
- **Two consecutive alerts on skipping the goal** (explanation, then "enter your weight?"). Rejected: two
  alerts in a row for one decision.
- **The whole goals screen as one step.** Built first, then rejected by the owner: body data, activity
  and the goal on one screen is too much at once for a first launch.
- **No welcome; the first step opens directly.** Built first, then rejected by the owner: a form asking
  for birth year and height with no word of why reads as an obstacle, not as setting up the app.
- **A weight step after a saved goal.** Rejected: the body data step has already asked for the weight,
  and the save logs it.
- **Offering the weight from the goal skip alert.** Built first, then rejected by the owner: a user who
  declines the goal logs the weight on the Dashboard.
- **Optional body data, with Continue always enabled.** Built first, then rejected by the owner: the next
  step then opens with a hint asking for the very fields the user has just passed over.
- **A *Not now* button on the welcome.** Built first, then rejected by the owner: skipping belongs to the
  steps.
- **Skip as a full-width button next to the primary one.** Built first, then rejected by the owner in favour
  of the navigation bar.
- **Its own KMP module for the rule.** Rejected: two small functions do not justify another XCFramework
  and build phase.

## Cross-cutting concerns

- **Firestore cost.** No new reads. One extra write per account, once.
- **Rules.** Unchanged, see *State*.
- **Accessibility.** See *Skip alert*. The loading state has an accessibility label. On the welcome the
  scribble is hidden and the greeting is a heading; see *Welcome screen* for the content that fades in.
- **Privacy policy and store forms.** No new data category: goal and weight are already declared by
  designs 0028 and 0030.
- **Migration.** None. Absence of the field is the starting state.
- **Other Dashboard prompts.** The sign-in spotlight ([design 0017](0017-sign-in-spotlight.md)) and the
  store review card ([design 0035](0035-store-review-prompt.md)) keep their own conditions and may appear
  on the Dashboard the onboarding has just closed, on iOS after the *Farewell*. Owner decision: neither waits for a
  later launch.

## Risks

| Risk | Impact | Mitigation |
|---|---|---|
| Every launch waits for the slowest of three reads and the version gate before the Dashboard appears | Slightly longer launch | All four already run in parallel; no read is added, and the reads gate the goal circle today |
| A read fails on the launch where the onboarding should appear | Onboarding is postponed | Retried on the next cold launch; nothing is written |
| Two devices open the onboarding before either finishes | It is shown on both | Both write through `mergeAsync`; the later write wins, both values mean resolved |
| A future client writes a new state value | Older clients could re-show the onboarding | An unknown value reads as resolved |
| The 3-second delay is perceived as obstructive | Annoyed users | Owner decision; the body tells the user where to set the value later |

## Outcome

Filled in once after shipping.
