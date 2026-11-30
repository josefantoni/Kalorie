# Android client — conventions for Claude

This file applies to everything under `Android/`. The root `CLAUDE.md` still applies for language,
documentation, code navigation, commits and the general working rules. `iOS/CLAUDE.md` does not
apply here, but it holds the architecture and patterns this app ports. Why the app is written this way is
[ADR 0038](../docs/adr/0038-android-client-mirrors-the-ios-architecture-natively.md).

## The one rule

**The Android app is a port of the iOS app, not a new design.** Before writing any Kotlin type,
find its Swift original in `iOS/Kalorie/` by name, read it, and port it with the same name,
the same dependencies, the same `State` cases and the same tests. When something has no iOS
counterpart, say so and ask; do not invent a structure.

**Exception: clickable rows.** iOS draws a disclosure chevron on a pushed row by itself, so no
Swift code mentions it. On Android a ripple appears only while the row is pressed, so the user cannot
tell at rest that the row is clickable. Every row that pushes a screen or opens a detail carries a
trailing `Icons.AutoMirrored.Filled.KeyboardArrowRight` in `onSurfaceVariant`, even though the
Swift code has no icon there. Check iOS for `NavigationLink`, not just for `chevron`.

**Exception: tinted surfaces.** iOS draws the Dashboard's day strip as Liquid Glass, which Android does not
have. Android's day strip and the contribution hint card use `tintedSurfaceColor()`
(`components/TintedSurfaceColor.kt`) instead, which is `accentSecondary`, so they read as faintly green. This is a deliberate difference, not a bug
([design 0029](../docs/design/0029-catalogue-contribution-hint.md)).

Before porting behaviour, read the `Cross-platform` and `Backend` records for that area. The
*Read first:* line of each section in `docs/ARCHITECTURE.md` lists them. They are requirements
here. `iOS`-scoped records are only precedent.

When a ported rule has a fixture in `fixtures/`, the port's tests read it at test time, and a
failing case means the port is wrong — iOS is the reference
([ADR 0039](../docs/adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md)).

## Stack

| Concern | Choice |
|---|---|
| Language / UI | Kotlin 2.4.10 ([ADR 0034](../docs/adr/0034-kotlin-toolchain-pinned-at-2.4.10-across-kmp-modules.md)), Jetpack Compose, Material 3 |
| Build | AGP 9.x, `compileSdk` 37, forced by ExportKit ([ADR 0037](../docs/adr/0037-shared-modules-target-ios-and-jvm-and-are-consumed-by-composite-build.md)); `minSdk` 29, so only Android 10 and newer is supported |
| Shared logic | MacroKit, MealKit, TextKit, ExportKit via `includeBuild`, as ADR 0037 shows |
| State | `androidx.lifecycle.ViewModel` + `StateFlow` |
| Navigation | Navigation 3 for pushed screens; `ModalBottomSheet` for sheets, `PromptAlert` for alerts |
| Backend | Official Firebase Android SDK (BoM), `kotlinx-coroutines-play-services` for `.await()` |
| Serialization | kotlinx.serialization for DTOs — never `DocumentSnapshot.toObject()` |
| Tests | JUnit 4, `kotlinx-coroutines-test`, hand-written fakes |
| DI | Configurators by hand — no Hilt, Dagger or Koin |

## Layers, iOS → Android

| iOS | Android |
|---|---|
| `protocol XUseCaseProtocol` + `struct XUseCase` | `interface XUseCaseProtocol` + `class XUseCase` |
| `func callAsFunction(...) async throws` | `suspend operator fun invoke(...)` |
| `final class XViewModel: ObservableObject` | `class XViewModel(...) : ViewModel()` |
| `@Published private(set) var state: State` | `private val _state = MutableStateFlow<State>(State.Idle)` + `val state: StateFlow<State>` |
| `enum State { case idle, loading, error(String) }` | `sealed interface State { data object Idle; data object Loading; data class Error(val message: String) }` |
| `@Published var isXPresented = false` | `MutableStateFlow(false)`, rendered as a sheet or dialog |
| `.task { await viewModel.onAppear() }` | `LaunchedEffect(Unit) { viewModel.onAppear() }` |
| `@StateObject` created in a Configurator | `viewModel { XViewModel(...) }` inside the Configurator's `@Composable createView` |
| `navigationDestination(for:)` + Router | Navigation 3 back stack of typed keys; the Router's `make…View` functions are the entry provider |
| `…Domain` struct | `data class`, no Firebase or serialization annotations |
| `…DTO` with `CodingKeys` | `@Serializable data class` with `@SerialName("snake_case")` |
| `enum XError: Error` | `sealed class XError : Exception()` |
| `#if DEBUG struct XFake` in the same file | `XFake` in `app/src/debug/`, the same package |
| `Constants.Firestore` | `object Constants { object Firestore { ... } }` — the only place a path string is written |

Packages mirror the iOS folders under `antoni.kalorie`: `core.usecases`, `core.models`,
`core.networking`, `features.dashboard`, and so on.

## Editable fields

Every editable text or number has an underline: `outlineVariant` at rest, `primary` and thicker while
focused. iOS draws no line, so this is a deliberate Android deviation — without it a value in a row
does not read as editable. `FloatingLabelTextField` and `NumericRowTextField` both draw it, so never
hide it per call site. `FloatingLabelTextField` draws its own line inset 16 dp from both sides, the
same as `SectionCardDivider` and the iOS 26 list separators, so do not add padding around the field to move it. A field alone in its card (food search, meal name) passes `isUnderlineFullWidth = true` and draws the line edge to edge. The food name in the food form shares its card with other fields, so it keeps the inset line. The underline doubles as a separator: do not put a `SectionCardDivider`
directly after a field.

## Screen layout and spacing

Every screen that stacks `SectionCard`s is built on `SectionStack` (scrolling `Column`) or `LazySectionStack`
(`LazyColumn`), both in `components/SectionStack.kt`. They give 8 dp of padding at the bottom and 8 dp between
children, none at the top (the top bar already leaves about 16 dp under its title); `SectionCard` adds its own
4 dp above and below, so the result is 4 dp from the top bar, 16 dp between blocks and 12 dp at the bottom.

**The Scaffold's bottom inset belongs to the scrolling content, never to its container.** The outer container takes
`padding(innerPadding.excludingBottom())` and the stack takes `contentPadding = innerPadding.bottomOnly()`, including
the stacks of empty and error states. Plain `padding(innerPadding)` on the container cuts the content off above the
gesture bar and leaves an empty band over it. This holds for every screen with scrolling content, a custom
`LazyColumn` too: add `innerPadding.calculateBottomPadding()` to its own `contentPadding`, and to anything else
anchored to the bottom edge. The same applies when a `bottomBar` is only sometimes shown. A screen whose `bottomBar`
is always there, or whose content does not scroll, may pad the container. Outside a `ModalBottomSheet` (which pads for
the keyboard itself), a container with `imePadding()` consumes only the `excludingBottom()` part, or the keyboard
covers its bottom edge by the navigation bar's height.

The Done button of `KeyboardDoneContainer` floats over the content, with no strip of its own. A text field stays above
it through `Modifier.keepAboveKeyboardDone()`, which the shared fields already carry, and a list can scroll its last
field that far because it adds `LocalKeyboardDoneClearance` to its bottom padding (`SectionStack` does; a custom
`LazyColumn` must do it itself).

- **Never write `padding(top = …)` on a card, a `Spacer` between blocks or your own `spacedBy`.** The rhythm
  lives in one place.
- **A section title is `SectionGroup(title, trailing)`** wrapping its card, never a loose `Text`. It sits
  16 dp below the previous card and 6 dp above its own. No screen has a different title gap, Settings included.
- **A loose element outside a card** (full-width button, segmented picker, add badge) carries
  `padding(horizontal = 16.dp, vertical = 4.dp)`, the same 4 dp a card has, so its gaps match the cards'.
  Several buttons in a row share one `Column` with `spacedBy(16.dp)`.
- Every screen that shows information is a card stack, as on iOS where it is a `List` of `Section`s. A new
  detail screen starts from `SectionStack`, not from a `Column` with its own padding.

## Primary buttons

A full-width primary action (Export, Create, Approve, Delete) is `PrimaryButton`
(`components/PrimaryButton.kt`) with `PrimaryButtonStyle.PRIMARY` (accent) or `DESTRUCTIVE`
(`AppColors.error`): 56 dp, bold white text. It mirrors the iOS component of the same name. Never
call `Button` directly for these, and never use `colorScheme.error` for the fill — in dark mode its
text is not white.

## Badge button

A round accent button with a white icon is `BadgeButton` (`components/BadgeButton.kt`): by default a
36 dp `FilledIconButton` with a 20 dp icon, with `icon`, `enabled`, `contentDescription` and `size`
parameters (the icon scales with `size`; only the weight badge on the Dashboard passes a smaller one).
It mirrors the iOS component of the same name. Never call `FilledIconButton` or
`Icons.Outlined.AddCircle` directly for this.

- **A button in a section header** (`SectionGroup`'s `trailing`) is a 28 dp `BadgeButton`, never a text button.
- **Add a row** (new portion, new meal in the settings layout) is `BadgeButton(icon = Icons.Filled.Add, …)`.
- **A button inside a text field** is passed to `FloatingLabelTextField(trailingButton = { BadgeButton(...) })`.
  The field passes it to the Material `trailingIcon` slot, centred on label + text, 12 dp from the edge,
  without adding height. Never put the field and an `IconButton` side by side in a `Row`.

## Prompt card

A card that asks the user for one thing (an accent badge with an icon, a title, a message and a single button) is
`PromptCard` (`components/PromptCard.kt`), with an optional close button. It mirrors the iOS component of the same
name. Never rebuild it at the call site. Inline in a screen it is used as is (`ReviewPromptCard`). As a dialog
it is an alert. The card has `tintedSurfaceColor()`, the colour of the hint card, inline and in an alert alike. An
alert's text field has the iOS colour, and an alert dims the screen by 40 % as on iOS.

**Alert** — every alert is `PromptAlert` (`components/PromptAlert.kt`), never Material's `AlertDialog`:
`PromptAlert(item) { … }` for an error, `PromptAlert(icon, title, primary, …)` for a confirmation. It has one
button or two side by side (centred). There is never a *Cancel* button: pass `onCancel`, which draws an X in the top
right corner and is what the system back runs. Without `onCancel`, back runs `secondary` (on the left), else
`primary`, so that one must be the harmless one. A tap outside does nothing. `isDestructive` turns a button red.
`isPrimaryDelayed` shows only a ring in place of both buttons for 3 s and is used only by the onboarding skip. It mirrors iOS. A
dialog that takes text passes `input = PromptCardInput(…)`: a field five lines tall that grows to eight and takes the
focus, and the button is centred. The primary button is disabled while the text is blank or over `maxLength`; a counter shows only with a limit.
Such an alert has the keyboard's Done button above the keyboard, as on iOS.

## Push navigation

Every iOS push (`NavigationStack`, `navigationDestination`) is a `NavDisplay` on Android with all three
transition specs from `components/PushTransitions.kt`, the steps of a full-screen flow included. Screens are
never swapped with a bare `when`: Compose animates nothing by itself, so the swap is instant.

## Wheel picker row

A row that opens a picker popup (`WheelRow` on the goals screen) shows its value and the `UnfoldMore` icon both in
`primary`, so it reads as tappable; the title keeps the default colour. An unset value is "—" in the same colour.
iOS does the same.

## Wire contract gotchas

- **Missing required field = failed decode**, as on iOS. A DTO property with no default value is
  required on read. Give a default only where ARCHITECTURE § 1.7 says the field is optional.
- **Dates are seconds since 1970 as a `Double`**, never milliseconds and never a Firestore
  `Timestamp` ([ADR 0008](../docs/adr/0008-dates-as-epoch-seconds-not-firestore-timestamp.md)).
  `System.currentTimeMillis()` must be divided by 1000.
- **UUID ids are uppercase.** `UUID.randomUUID().toString()` is lowercase, and the rules refuse it
  without saying why (ARCHITECTURE § 1.2). Always write `.uppercase()`.
- **`setAsync` overwrites the whole document.** Send every field.

## Strings

`res/values-cs/strings.xml` (Czech), `res/values-sk/strings.xml` (Slovak) and `res/values/strings.xml` (English, the default for every other device language) are **generated** from
`localisation/strings.json`, the single source shared with iOS; never edit them by hand. Keys are
1:1 with iOS, so a new string is added to that JSON and then `npm run generate-strings` is run in
`scripts/`. A string only Android needs still goes into the same file.

## Code style

- Official Kotlin coding conventions, enforced by ktlint (`./gradlew :app:ktlintCheck`, fix with `ktlintFormat`; rules in `Android/.editorconfig`). The Swift formatting rules
  in `iOS/CLAUDE.md` do not carry over.
- **Never use `!!`.** Use `?: throw`, `?: fallback`, or restructure so the nullable never appears.
- Trailing lambda syntax whenever the last parameter is a function.
- The same `// MARK: - Properties` / `// MARK: - Init` / `// MARK: - Body` / `// MARK: - Functions`
  headers as iOS, so paired files read alike. Kotlin has no `// MARK:` convention; use them
  anyway.
- **Properties go first.** Every stored property of a type sits in `// MARK: - Properties` at the start of the
  type, never between or after the `init` blocks and functions. A `companion object` stays at the end of its class,
  as the Kotlin conventions say, and the rule applies inside it. Computed properties (a custom `get()`) are exempt.
  The iOS rule is the same.
- File-level `private val` / `private const val` go at the top of the file, right below the imports, never
  between or after declarations. Private extension properties are declarations, not constants, and stay with
  the code that uses them.
- No comments beyond what the root `CLAUDE.md` allows.

## Testing

- Every use case gets a test class ported from its iOS `…Tests.swift`, with the same test names.
- `makeSUT()` returns the SUT and its fakes. Use `runTest { }` for suspend code.
- No MockK, no Mockito. Fakes are hand-written classes implementing the `…Protocol` interface.

## Running things

- `./gradlew :app:assembleDebug` to check the build, and `./gradlew :app:testDebugUnitTest` for
  unit tests.
- **Never start or click through the Android emulator** to check a change. The user tests on a
  device by hand, as with the iOS Simulator.

## App Check debug tokens

App Check is installed but not enforced on Storage and Firestore (console status: Monitoring; enforcement is a later step, see design 0026). Debug builds use the debug provider, so every new emulator or debug device must have its debug token registered under Firebase Console → App Check → app menu → Manage debug tokens. The provider prints the token on first launch (logcat). Once enforcement is on, an unregistered build gets `permission-denied`. A token is a credential, do not commit it.
