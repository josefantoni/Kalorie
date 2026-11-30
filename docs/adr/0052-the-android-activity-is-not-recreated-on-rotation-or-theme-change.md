# 0052. The Android activity is not recreated on rotation or a theme change

- **Status:** Accepted
- **Scope:** Android
- **Date:** 2026-11-29

## Context

Android recreates the activity on a configuration change and composes the UI from scratch. View
models in the activity's store survive that, but most sheets keep theirs in a store held by
`remember` (`rememberDialogViewModelStoreOwner`), so rotating the phone or switching the theme
dropped what the user had typed. Writes launched from a composable's scope were cancelled half way.

The alternative was to make every screen survive recreation: give each sheet a store that outlives
it, keep callbacks that capture a composable's scope out of view models and move writes into view
model scopes. It was tried on the add food sheet alone and needed an extra store owner tied to the
Dashboard session, and it still left the screens around that sheet and the writes started from them
to be done one at a time.

Locking the orientation was rejected. Android ignores the lock on large screens for the SDK level the
app targets, a theme switch would still recreate the activity, and iOS allows landscape.

## Decision

`MainActivity` declares `android:configChanges` for `orientation`, `screenSize`, `screenLayout`,
`smallestScreenSize` and `uiMode`. Compose recomposes with the new configuration.

What is resolved only once has to follow by hand:

- `MainActivity.onConfigurationChanged` calls `enableEdgeToEdge()` again for the system bar icons
  and sets the window background again, which comes from the XML theme.
- A `ModalBottomSheet` has a window of its own and picks its system bar icon colour only when it
  creates it, so every sheet calls `SheetSystemBarsAppearance()` in its content.
- A `NumberPicker` takes its divider colour from the theme only when it is created, so it is keyed
  by `isSystemInDarkTheme()`.
- A camera preview that analyses frames uses `LifecycleCameraController`, which follows the display
  rotation. A hand-bound `ImageAnalysis` keeps the rotation it was created with.
- `withDynamicTypeLimit` overrides the font scale and nothing else. A full copy of the configuration
  would pin the orientation and theme the activity started with.

`fontScale`, `density` and the locale are not declared. The font size limit is applied in
`attachBaseContext`, which runs only for a new activity, and `DashboardConfigurator` keys its view
model by language.

## Consequences

- Sheets, typed text and writes in flight survive rotation, window resizing and a theme switch on
  every screen, without any code in the screen.
- Everything else still recreates the activity, among others a change of font size, display size or
  language, and the process can still be killed. What lives only in `remember` or in a dialog's view
  model store is lost then, and a write started from a composable's scope is cancelled. This is
  accepted, because these rarely happen in the middle of typing. A camera, gallery or camera permission
  result for the food photo that arrives after such a recreation or after a process death is discarded on
  purpose: `FoodPhotoSource` accepts results only for requests it started. Otherwise the result lands in the
  next form composed at the same place, possibly another food's.
- The Dashboard view model of each language stays in the activity's store, so switching the language and back
  without a process death reuses the first one. It does not load again on appearing: it can show the foods from
  before the switch until a pull to refresh, and reopen an add food sheet that was open, with its previously
  selected day. No data is lost or duplicated. This is accepted, because it takes two language switches within
  one run of the app.
- An Apple sign-in whose process dies while the browser is open is lost without a message: the app returns
  signed out, and a second attempt works. This is accepted. The app does not collect `pendingAuthResult`,
  because that would mean resuming the account linking or merge after a restart.
- Saving the onboarding goal writes the goal, the body weight and the onboarding state one after another. A
  process that dies between the first two keeps the goal but never logs the weight, because the next launch
  sees a goal and closes the onboarding silently. Nothing is saved twice. This loss is accepted: it takes a
  kill within a fraction of a second, and the weight can be logged from the Dashboard.
- The one exception is the add food form. Its draft (`AddFoodDraft`), the sheet flag and the selected day are
  kept in the Dashboard's `SavedStateHandle`, so a process death restores the open sheet with what was typed.
  The draft records the pending photo request: the camera path, or a token for the gallery. After a restart
  `FoodPhotoSource` accepts only the result that matches the restored request, and no other photo source can
  take it. The processed photo is a file in `noBackupFilesDir/foodFormDraft`, deleted when the draft is cleared.
  If that file cannot be written, the app says so once, and the photo stays only in the open form.
- A new submission's id is saved in the draft before the write, and a retry with the same barcode and name
  language reuses it, so an interrupted write cannot become a second submission. A successful write drops the
  draft at once but keeps its photo file until the sheet is dismissed. A write that ends while the app is in the
  background therefore still restores the filled form after a process death, and sending it again overwrites the
  same submission. A retry may leave the first attempt's photo unreferenced in Storage; this is accepted.
- Do not remove the attribute as a shortcut: the screens rely on it.
- New code that reads the theme or the window size must read it during composition or in
  `onConfigurationChanged`, not once in `onCreate`. The same holds for a native view that is
  configured only when it is created.
