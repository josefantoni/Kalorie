# Project documentation

All project documentation and code comments are written in **English**, regardless of the
language used in day-to-day communication.

## Which document do I write?

Documents are separated by **lifecycle**, not by topic. Mixing them produces a document that
is neither a plan nor a description of reality.

| Document | Written | Lifecycle | Lives in |
|---|---|---|---|
| **Design doc** | Before implementation | **Frozen** once merged to `main` — a historical record of why we built it this way; living until then. Afterwards only its **Status** line, its **Outcome** section and a marked `iOS`-scoped update may change (below) | `docs/design/` |
| **ADR** | When a decision is made | **Immutable** once merged to `main` — never edited except its **Status** line, only superseded by a newer ADR; editable until then | `docs/adr/` |
| **Architecture overview** | While documenting or changing code | **Living** — the current state; wins over every ADR and design doc it contradicts | `docs/ARCHITECTURE.md` |
| **Setup / runbook** | When manual configuration exists | **Living** — updated whenever the environment changes | `docs/SETUP.md` |
| **Code comment** | While writing the code | Lives and dies with the code it explains | Next to the code |
| **Status, review findings, test counts** | — | Belongs in the commit message or the PR, and dies there | Not in `docs/` |

The rule of thumb:

> Knowledge about **one piece of code** belongs next to that code.
> A decision that shapes **several pieces** belongs in an ADR.
> **Status** belongs in the PR and dies there.

### Do not update a shipped design doc

Once a feature is implemented, the design doc stops being maintained. Appending
implementation notes to it turns earlier sections into lies — "what is missing" lists things
that now exist, "decisions to make" describes decisions already made. If the design turned out
wrong, write a new ADR that supersedes it; do not rewrite history.

The one exception is the **Outcome** section itself: the template already has it "filled in
once" after shipping, to record what actually happened against the plan. That is the design doc
doing its job, not an update to it.

A **genuinely new decision** made after shipping — not a correction of what the Outcome section
already covers, a fact that turns out not to hold — is a second decision, not an outcome, and
where it goes depends on scope:

- **`Backend` or `Cross-platform`** — MUST get its own ADR. A second client, and
  `ARCHITECTURE.md`'s per-section *Read first:* lists, discover obligations by scanning the ADR
  index; a paragraph inserted into an already-frozen design doc is invisible to both.
- **`iOS`-only** — MAY be recorded as a clearly marked, dated addition to the design doc (e.g. a
  `**Update — ...**` paragraph), since no second client depends on finding it anywhere else and
  there is no supersession chain to maintain.

So a design doc edited after shipping is not itself a finding — check first whether the edit is
the Outcome section, a marked `iOS`-scoped update, a Status line, or an undeclared `Backend` /
`Cross-platform` decision with no ADR behind it. Only the last of those is the problem.

### Which document wins

Frozen documents describe what was decided **then**. Later work refines them without a new
decision — a field is renamed, a limit changes, a screen gains a state — and that refinement is
recorded in `ARCHITECTURE.md` only. So when the sources disagree:

0. **The code** — what actually runs. When `ARCHITECTURE.md` disagrees with it, that is a
   finding against `ARCHITECTURE.md`: fix the description (or the code, if the description states
   the intended behaviour), never trust the description over the code.
1. **`ARCHITECTURE.md`** — the current state as described. It wins over every document below it.
2. **A later ADR or design doc** — wins over an earlier ADR or design doc it supersedes.
3. **An earlier ADR or design doc** — still in force for whatever the two above do not contradict,
   and still the record of *why*.

### Marking a frozen document as outdated

A frozen document that no longer matches the current state is not rewritten, but it must not
look current either. Its **Status** line is the one thing that may change after merge to say so (beside a design
doc's Outcome section and a marked `iOS`-scoped update, see above), and it points at what replaced it:

```markdown
- **Status:** Implemented in `abc1234` — partly outdated, current state: ARCHITECTURE § 3.4
- **Status:** Superseded in part by [0044](0044-....md)
```

The rule that keeps this honest: **a commit that changes a section of `ARCHITECTURE.md` so it
contradicts a document on that section's *Read first:* line updates that document's Status line
in the same commit**, and the index below with it.

Whether the change also needs an ADR depends on what it is:

- **A refinement** — a new field, a changed limit or copy, a detail the original document did not
  decide on purpose. `ARCHITECTURE.md` plus the Status line is enough.
- **A reversal** — the change undoes something the earlier document decided deliberately, or that
  a reader could plausibly undo again by accident. That is a new decision; for `Backend` or
  `Cross-platform` scope it gets its own ADR, as above.

### Documenting code that already exists

Most of the app was written before this process existed. Documenting it retroactively is worth
doing, but **not as a design doc** — a design doc argues for a plan, and writing one for code
that already ships produces a fiction that pretends the outcome was foreseen. Retroactive work
splits into three real outputs:

| Output | What it is | Where |
|---|---|---|
| **Architecture overview** | A description of what exists: layers, data model, how a feature is wired. Living — updated when the structure changes. | `docs/ARCHITECTURE.md` |
| **Backfilled ADRs** | Decisions already in effect that a reader could plausibly undo by accident. Written with their real rationale, not a reconstructed one. | `docs/adr/` |
| **Audit findings** | Bugs, inconsistencies, stale assumptions the review turned up. | `TODO.md`, or fixed straight away |

### Search the docs before you claim something

The same rule this project applies to code — *search first, never open a file just to look
around* — applies here. Before writing an ADR, an audit finding, or any statement about how
something works and why, grep for the identifiers involved:

```
grep -rl "food_item_id" docs/
```

**Frozen means do not edit, not do not read.** A decision recorded in a shipped design doc is
still in force unless `ARCHITECTURE.md` or a later ADR or design doc says otherwise (see *Which document wins*),
and writing "nobody considered this" or "this needs deciding" about one is wrong even when the
code really is broken. [ARCHITECTURE.md](ARCHITECTURE.md) is the entry point: each
section opens with a **Read first:** line naming the ADRs and design docs for that area, so one
section is the whole reading list and nothing else has to be opened.

Two consequences worth stating:

- A conflict between the code and a design doc is a **finding** — unless `ARCHITECTURE.md`
  already describes the code as it is. Then the design doc is merely outdated: mark its Status
  line, do not correct its body.
- If a design doc already accepts a risk and names its mitigation, a finding about it is not
  void — but it must say so and narrow to what genuinely remains.

Two rules keep this from becoming busywork:

- **Analyse an area just before you change it**, not speculatively. That is when the findings
  feed a real decision instead of a document nobody reads.
- **If the reason for a decision cannot be reconstructed, say so** rather than inventing one.
  "This was inherited and nobody remembers why" is a legitimate ADR context, and it is the one
  that tells the next reader the decision is safe to revisit.

## Platform scope

The project targets iOS today, but the backend is shared and an Android client is a realistic
future direction. Every design doc and ADR therefore declares a **Scope**:

| Scope | Meaning | Consequence for a second platform |
|---|---|---|
| `Backend` | Firestore data model, security rules, Cloud Functions | One implementation serves all clients. Changing it affects every platform at once. |
| `Cross-platform` | Behaviour every client must implement identically | Re-implemented per platform. Clients must not diverge, or they corrupt each other's data. |
| `iOS` | Implementation detail of this client | Another platform is free to decide differently. |
| `Android` | Implementation detail of the Android client | iOS is free to decide differently. |

Getting this label right is what makes these documents reusable later: when the Android client
is written, `Backend` and `Cross-platform` records are requirements, and `iOS` records are
merely precedent.

## Standards these follow

- **ADR** — Architecture Decision Record, [Michael Nygard's format](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions)
  (*Context → Decision → Consequences*), as popularised by the [MADR](https://adr.github.io/madr/) template.
- **Design doc** — Google-style design doc (*Context and scope → Goals and non-goals → Design →
  Alternatives considered → Cross-cutting concerns*), frozen after implementation.
- **RFC 2119** — MUST / SHOULD / MAY, when a requirement needs to be unambiguous.

`arc42` and the `C4 model` are deliberately not used — they document a whole system as a living
artefact, which is more process than a project this size can keep honest.

## Templates

### Design doc — `docs/design/NNNN-short-title.md`

```markdown
# Design: <Title>

- **Status:** Draft | Approved | Implemented in `<commit>` | Superseded by <link>
  (append ` — partly outdated, current state: ARCHITECTURE § <n>` or ` — superseded in part by <link>` once later work changes it)
- **Scope:** Backend | Cross-platform | iOS  (list all that apply)
- **Date:** YYYY-MM-DD

## Context and scope
What exists today, what problem this solves, and where the boundary of this document is.

## Goals
What success looks like, in terms a reader can check.

## Non-goals
What this deliberately does not solve. This section prevents scope creep and is usually the
most useful part six months later.

## Design
The proposal. Per-area subsections; call out anything that constrains other platforms.

## Alternatives considered
Each with the reason it was rejected. A rejected option with no reason is not an alternative,
it is a footnote.

## Cross-cutting concerns
Security, privacy, offline behaviour, App Store / Play Store requirements, migration of
existing data.

## Risks
Risk → impact → mitigation.

## Outcome
Filled in once. Link the implementing commit and the ADRs this produced. Then stop editing
the document.
```

### ADR — `docs/adr/NNNN-short-title.md`

```markdown
# NNNN. <Decision, phrased as a statement>

- **Status:** Accepted | Superseded by <link>
  (append ` — partly outdated, current state: ARCHITECTURE § <n>` or ` — superseded in part by <link>` once later work changes it)
- **Scope:** Backend | Cross-platform | iOS
- **Date:** YYYY-MM-DD

## Context
The forces at play: constraints, requirements, what made this a decision rather than an
obvious default.

## Decision
What we do, in the active voice. One decision per record.

## Consequences
What becomes easier, what becomes harder, and what a future reader must not undo without
understanding why.
```

## Index

### Architecture

| Document | Covers |
|---|---|
| [ARCHITECTURE.md](ARCHITECTURE.md) | Living description of what exists, area by area. Currently: data layer and Firestore model; food search and catalogue; dashboard and meal types; food entry flow; cross-cutting concerns; authentication; catalogue moderation; data export. |

### Design docs

| # | Title | Status | Scope |
|---|---|---|---|
| [0001](design/0001-user-authentication.md) | User authentication | Implemented, partly outdated | Backend, Cross-platform, iOS |
| [0002](design/0002-google-sign-in.md) | Google sign-in as a second provider | Implemented, superseded in part by design 0025 and ADR 0045, partly outdated | Cross-platform, iOS |
| [0003](design/0003-favourite-foods.md) | Favourite foods | Implemented, partly outdated, superseded in part by design 0040 and ADR 0054 | Backend, Cross-platform, iOS |
| [0004](design/0004-shared-macro-calculation-module.md) | Shared macro calculation module (Kotlin Multiplatform) | Implemented, partly outdated | Cross-platform, iOS |
| [0005](design/0005-meal-window-and-html-entity-decoding.md) | Meal-window arithmetic and HTML entity decoding (Kotlin Multiplatform) | Implemented, partly outdated | Cross-platform, iOS |
| [0006](design/0006-own-daily-meals.md) | My created meals | Implemented, partly outdated | Backend, Cross-platform, iOS |
| [0007](design/0007-crash-reporting-and-logging.md) | Crash reporting and structured logging | Implemented, superseded in part by ADR 0053 | iOS, Android |
| [0008](design/0008-food-portions.md) | Food portions | Implemented, partly outdated, superseded in part by ADR 0043 and ADR 0047 | Backend, Cross-platform, iOS |
| [0009](design/0009-catalogue-moderation.md) | Catalogue moderation | Implemented, partly outdated | Backend, Cross-platform, iOS |
| [0010](design/0010-nutrition-label-photo-prefill.md) | Pre-filling the food form from a photo of the packaging | Implemented, superseded in part by design 0013, partly outdated | Cross-platform |
| [0011](design/0011-food-measure-grams-or-millilitres.md) | A food measured in grams or millilitres | Implemented, superseded in part by ADR 0047 | Backend, Cross-platform, iOS |
| [0012](design/0012-report-incorrect-catalogue-data.md) | Reporting incorrect data on a catalogue item | Implemented, superseded in part by design 0033, partly outdated | Backend, Cross-platform, iOS |
| [0013](design/0013-catalogue-item-without-barcode.md) | Manual entry of a catalogue item without a barcode | Implemented | Backend, Cross-platform, iOS |
| [0014](design/0014-data-export.md) | Exporting consumed food to PDF or Excel | Implemented, partly outdated | Cross-platform, iOS |
| [0015](design/0015-account-deletion-web-page.md) | Account deletion web page for Google Play | Implemented, superseded in part by design 0033 | Backend |
| [0016](design/0016-copy-meal-to-another-window.md) | Copying a meal to another window and day | Implemented, superseded in part by ADR 0041 | Cross-platform, iOS, Android |
| [0017](design/0017-sign-in-spotlight.md) | Sign-in spotlight | Implemented | Cross-platform, iOS, Android |
| [0018](design/0018-feedback-by-mail.md) | Feedback by mail | Implemented | Cross-platform, iOS, Android |
| [0019](design/0019-alcoholic-drink-accuracy-hint.md) | Alcoholic-drink accuracy hint | Implemented | Backend, Cross-platform, iOS, Android |
| [0020](design/0020-search-ranked-by-log-frequency.md) | Search results ranked by log frequency | Implemented, superseded in part by ADR 0042, ADR 0044 and ADR 0054 | Backend, Cross-platform, iOS, Android |
| [0021](design/0021-privacy-policy.md) | Privacy policy | Implemented | Cross-platform, Backend, iOS, Android |
| [0022](design/0022-food-photos.md) | Food photos | Implemented, superseded in part by design 0031 and ADR 0049 | Backend, Cross-platform, iOS, Android |
| [0023](design/0023-support-development-tips.md) | Support development with in-app tips | Proposed, implemented and switched off | Cross-platform, iOS, Android |
| [0024](design/0024-move-entry-between-meals-by-drag.md) | Moving a logged entry to another meal by dragging it | Implemented, partly outdated | Cross-platform, iOS, Android |
| [0025](design/0025-linking-a-second-sign-in-provider.md) | Linking a second sign-in provider to one account | Implemented, partly outdated | Cross-platform, iOS, Android |
| [0026](design/0026-minimum-supported-version.md) | Minimum supported version | Implemented | Backend, Cross-platform, iOS, Android |
| [0027](design/0027-slovak-localisation.md) | Slovak localisation | Implemented, superseded in part by ADR 0048 and design 0034 | Cross-platform |
| [0028](design/0028-body-weight-tracking.md) | Body weight tracking | Implemented, partly outdated | Cross-platform |
| [0029](design/0029-catalogue-contribution-hint.md) | Catalogue contribution hint | Implemented, superseded in part by ADR 0050, partly outdated | Cross-platform, iOS, Android |
| [0030](design/0030-daily-goals.md) | Daily goals | Implemented, partly outdated | Cross-platform |
| [0031](design/0031-community-product-photos-and-notification-bell.md) | Community product photos and the notification bell | Implemented, superseded in part by design 0033 and ADR 0049 | Backend, Cross-platform, iOS, Android |
| [0032](design/0032-propagating-catalogue-changes.md) | Propagating catalogue name and photo changes into users' copies | Implemented, superseded in part by designs 0034 and 0040 | Backend |
| [0033](design/0033-user-notifications-for-own-reports-and-photos.md) | User notifications for own reports and photo suggestions | Implemented, partly outdated | Backend, Cross-platform, iOS, Android |
| [0034](design/0034-slovak-catalogue-names.md) | Slovak catalogue names | Implemented, partly outdated | Backend, Cross-platform, iOS, Android |
| [0035](design/0035-store-review-prompt.md) | Store review prompt | Implemented, superseded in part by ADR 0050 | Cross-platform, iOS, Android |
| [0036](design/0036-onboarding.md) | Onboarding | Implemented | Cross-platform, iOS, Android |
| [0037](design/0037-default-macro-split-by-weight-and-activity.md) | Default macro split by weight and activity | Implemented, partly outdated | Cross-platform |
| [0038](design/0038-in-app-announcements-in-the-notification-list.md) | In-app announcements in the notification list | Draft | Cross-platform, iOS, Android |
| [0039](design/0039-test-firebase-project.md) | A test Firebase project | Draft | Backend, iOS, Android |
| [0040](design/0040-favourites-in-one-document-with-recommended-foods.md) | Favourites in one document, with recommended foods | Implemented | Backend, Cross-platform, iOS, Android |
| [0041](design/0041-usage-statistics.md) | Usage statistics from data already in Firestore | Implemented | Backend |

### Decision records

| # | Decision | Status | Scope |
|---|---|---|---|
| [0001](adr/0001-anonymous-firebase-auth-as-device-identity.md) | Anonymous Firebase Auth as device identity | Partly outdated | Cross-platform |
| [0002](adr/0002-merge-anonymous-data-before-switching-accounts.md) | Merge anonymous data before switching accounts | Partly outdated | Cross-platform |
| [0003](adr/0003-separate-auth-command-provider.md) | Separate auth command provider from read-only auth provider | Accepted | iOS |
| [0004](adr/0004-migrate-usecase-exposes-two-methods.md) | MigrateAnonymousDataUseCase exposes two methods | Accepted | iOS |
| [0005](adr/0005-no-shared-sign-in-provider-abstraction.md) | Each sign-in provider gets its own use case, with no shared abstraction | Partly outdated | iOS |
| [0006](adr/0006-google-sign-in-identity-collisions.md) | A user reaching an existing account through the other provider is steered to it, with no override | Superseded in part by 0045 | Cross-platform |
| [0007](adr/0007-derive-missing-energy-kj-from-macros.md) | Missing energyKJ is derived from macros, not defaulted to 0 | Accepted | Cross-platform |
| [0008](adr/0008-dates-as-epoch-seconds-not-firestore-timestamp.md) | Dates are stored as epoch seconds, not as a Firestore `Timestamp` | Accepted | Backend, Cross-platform |
| [0009](adr/0009-denormalised-nutrition-snapshots.md) | Nutrition values are denormalised into every collection that references a food | Superseded in part by 0049 | Backend, Cross-platform |
| [0010](adr/0010-client-assigned-integer-meal-type-ids.md) | Meal type IDs are integers assigned by the client | Superseded in part by 0021 | Backend, Cross-platform |
| [0011](adr/0011-foodItems-writable-by-any-authenticated-client.md) | `foodItems` is writable by any authenticated client, pending the moderation flow | Superseded in part | Backend |
| [0012](adr/0012-external-food-is-surfaced-never-imported.md) | OpenFoodFacts results are surfaced to the user, never imported into the catalogue | Superseded in part by 0023 | Cross-platform |
| [0013](adr/0013-prefix-search-over-lowercased-name-fields.md) | Catalogue search is a Firestore prefix range over pre-lowercased name fields | Superseded in part, partly outdated | Backend, Cross-platform |
| [0014](adr/0014-meal-assignment-by-time-of-day-only.md) | A food is assigned to a meal by time of day alone, never by calendar date | Superseded in part, partly outdated | Cross-platform |
| [0015](adr/0015-dashboard-caches-a-month-and-derives-the-day.md) | The Dashboard fetches a whole month and derives every day view from it | Superseded by 0041 (invalidation only) | iOS |
| [0016](adr/0016-logged-entries-rescale-from-their-own-stored-values.md) | A logged entry is rescaled from its own stored values, never from the catalogue | Partly outdated | Cross-platform |
| [0017](adr/0017-optimistic-favourite-toggle-shared-by-protocol-extension.md) | Favourite toggling is an optimistic protocol extension, not a use case | Accepted | iOS |
| [0018](adr/0018-per-feature-error-alerts-with-no-global-handler.md) | Errors are presented per feature as a dismissible alert, with no global handler | Superseded in part by 0020, partly outdated | iOS |
| [0019](adr/0019-l10n-enum-over-the-string-catalogue.md) | Localized strings are reached through a hand-written `L10n` enum | Partly outdated | iOS |
| [0020](adr/0020-alertitem-carries-an-optional-message.md) | `AlertItem` carries an optional message alongside its title | Partly outdated | iOS |
| [0021](adr/0021-meal-type-ids-are-uuids.md) | Meal type ids are UUIDs, assigned client-side at creation | Accepted | Backend, Cross-platform |
| [0022](adr/0022-meal-assignment-may-be-pinned-by-the-user.md) | A logged food may be pinned to a meal type, overriding the time-of-day rule | Superseded in part | Backend, Cross-platform |
| [0023](adr/0023-external-search-gate-includes-favourites-and-meals.md) | External search fallback gate description corrected — favourites and saved meals count as "found" | Accepted | Cross-platform |
| [0024](adr/0024-token-array-field-for-whole-word-search.md) | A per-word prefix array closes the "second word" gap in catalogue search | Partly outdated, superseded in part by 0040, 0042, 0046, 0054 and design 0034 | Backend, Cross-platform |
| [0025](adr/0025-food-item-kind-discriminates-entry-origin.md) | `food_item_kind` discriminates what `food_item_id` points to | Superseded in part by 0044 | Backend, Cross-platform |
| [0026](adr/0026-js-backfill-duplicates-textkit-under-a-shared-fixture.md) | The JS backfill scripts' TextKit duplication is governed by a shared fixture | Superseded (Kotlin half) | Backend, Cross-platform |
| [0027](adr/0027-catalogue-writes-require-a-maintainer-claim.md) | Catalogue writes require a maintainer claim, with user contributions queued for approval | Partly outdated | Backend, Cross-platform |
| [0028](adr/0028-foodItemSubmissions-update-rule-validates-the-maintainer-branch.md) | The `foodItemSubmissions` update rule validates the maintainer branch too | Partly outdated | Backend |
| [0029](adr/0029-submitted-at-guards-foodItemSubmissions-concurrency.md) | `submitted_at` guards against concurrent writes to a `foodItemSubmissions` document | Partly outdated | Backend, Cross-platform |
| [0030](adr/0030-first-quantity-picker-option-is-the-preselected-unit.md) | The first quantity picker option is the preselected unit | Superseded in part by 0051 | Cross-platform, iOS |
| [0031](adr/0031-meal-type-pin-resolved-by-the-caller-not-the-save-use-case.md) | The meal-type pin is resolved by the caller, not by `SaveFoodConsumedUseCase` | Accepted | Cross-platform, iOS |
| [0032](adr/0032-unknown-optional-nutrient-shown-as-dash-not-zero.md) | An unknown optional nutrient is displayed as a dash, never as zero or a hidden row | Accepted | Cross-platform |
| [0033](adr/0033-created-meal-portions-editable-from-the-quantity-screen.md) | A created meal's portions can also be edited from the quantity screen | Accepted | iOS |
| [0034](adr/0034-kotlin-toolchain-pinned-at-2.4.10-across-kmp-modules.md) | All KMP modules build with one Kotlin version, 2.4.10 | Superseded in part | Cross-platform, iOS |
| [0035](adr/0035-meal-type-creation-rules-are-a-cross-platform-contract.md) | Meal-type creation rules — trimmed case-insensitive names, 30-minute minimum window — are a cross-platform contract | Accepted | Cross-platform |
| [0036](adr/0036-food-display-name-is-chosen-by-device-language-at-render-time.md) | The name shown for a food is chosen by device language at render time, never stored | Partly outdated | Cross-platform |
| [0037](adr/0037-shared-modules-target-ios-and-jvm-and-are-consumed-by-composite-build.md) | Shared KMP modules target iOS and JVM and are consumed by composite build | Accepted | Cross-platform |
| [0038](adr/0038-android-client-mirrors-the-ios-architecture-natively.md) | The Android client is native Kotlin mirroring the iOS architecture, sharing only pure logic | Partly outdated | Android |
| [0039](adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md) | Swift-only rules either move into KMP or are pinned by shared golden-vector fixtures | Partly outdated, superseded in part by 0054 | Cross-platform, Backend |
| [0040](adr/0040-search-is-diacritic-insensitive-everywhere-and-drops-the-lowercase-queries.md) | Search is diacritic-insensitive everywhere, no longer queries the lowercase fields, and needs two characters | Partly outdated, superseded in part by 0042 and 0054 | Backend, Cross-platform, iOS, Android |
| [0041](adr/0041-dashboard-reloads-only-the-affected-day-after-a-write-or-foreground.md) | The Dashboard reloads only the affected day after a write or on returning to the foreground | Accepted | iOS, Android |
| [0042](adr/0042-search-matches-the-displayed-name-only.md) | Search matches the displayed name only | Partly outdated | Cross-platform |
| [0043](adr/0043-portion-names-are-localized-and-normalized-at-render-time.md) | Portion names are localized and normalized at render time | Superseded in part by 0048 | Cross-platform |
| [0044](adr/0044-external-favourites-are-upgraded-when-the-food-enters-the-catalogue.md) | An `external` food is upgraded to its catalogue version when it appears in `foodItems` | Accepted | Backend, Cross-platform |
| [0045](adr/0045-signed-in-users-may-link-the-other-provider.md) | A signed-in user may link the other provider; existing named accounts are never merged | Accepted | Cross-platform |
| [0046](adr/0046-search-words-are-trimmed-of-edge-punctuation.md) | Search words are trimmed of edge punctuation, not split on it | Superseded in part by 0054 | Cross-platform |
| [0047](adr/0047-openfoodfacts-serving-quantity-sets-one-portion-and-the-measure.md) | OpenFoodFacts `serving_quantity` sets one portion and the measure | Accepted | Cross-platform |
| [0048](adr/0048-portion-names-have-slovak-forms.md) | Portion names have Slovak forms and follow the app's resolved language | Superseded in part by design 0034 | Cross-platform |
| [0049](adr/0049-catalogue-names-and-photos-propagate-into-users-copies.md) | Catalogue names and photos propagate into users' copies | Superseded in part by design 0034 | Backend |
| [0050](adr/0050-the-tinted-card-colour-is-opaque.md) | The tinted card colour is opaque and the same on both platforms | Accepted | Cross-platform |
| [0051](adr/0051-the-default-personal-portion-never-replaces-a-typed-amount.md) | The default personal portion never replaces a typed amount | Accepted | Cross-platform |
| [0052](adr/0052-the-android-activity-is-not-recreated-on-rotation-or-theme-change.md) | The Android activity is not recreated on rotation or a theme change | Accepted | Android |
| [0053](adr/0053-the-android-release-build-is-shrunk-and-obfuscated-by-r8.md) | The Android release build is shrunk and obfuscated by R8 | Accepted | Android |
| [0054](adr/0054-search-requires-every-typed-word-and-ranks-by-name-match.md) | Search requires every typed word and ranks by how the name matches | Partly outdated, current state: ARCHITECTURE § 2.2 | Cross-platform, iOS, Android |
